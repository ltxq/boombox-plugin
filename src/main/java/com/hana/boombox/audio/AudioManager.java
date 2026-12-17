package com.hana.boombox.audio;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.resolvers.PlatformResolver;
import com.hana.boombox.audio.resolvers.ResilientSoundCloudFormatHandler;
import com.hana.boombox.audio.resolvers.ResilientSoundCloudHttpContextFilter;
import com.hana.boombox.i18n.Lang;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import com.sedmelluq.discord.lavaplayer.format.StandardAudioDataFormats;
import com.sedmelluq.discord.lavaplayer.player.AudioConfiguration;
import com.sedmelluq.discord.lavaplayer.player.AudioLoadResultHandler;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.player.DefaultAudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManagers;
import com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudClientIdTracker;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterfaceManager;
import com.sedmelluq.discord.lavaplayer.track.AudioPlaylist;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import dev.lavalink.youtube.clients.*;
import org.bukkit.command.CommandSender;
import com.sedmelluq.discord.lavaplayer.tools.JsonBrowser;
import dev.lavalink.youtube.http.YoutubeOauth2Handler;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class AudioManager {

    private final HanaBoombox plugin;
    private final AudioPlayerManager playerManager;
    private final Map<UUID, PlayerBoomboxSession> activeSessions = new ConcurrentHashMap<>();
    /** YouTube source ที่สลับตัวจริงได้ระหว่างรัน (เช่น หลังทำ OAuth สำเร็จ) */
    private final SwitchableYoutubeSource ytSwitch;
    private final YoutubeBlockTracker youtubeBlock = new YoutubeBlockTracker();
    private volatile long lastOauthPromptTime = 0;
    private static final long OAUTH_PROMPT_INTERVAL_MS = 6 * 60 * 60 * 1000L;
    private volatile boolean shuttingDown = false;

    public AudioManager(HanaBoombox plugin) {
        this.plugin = plugin;
        this.playerManager = new DefaultAudioPlayerManager();

        // Configure 48kHz Stereo 16-bit Big-Endian PCM format for Simple Voice Chat (matches 48000Hz exactly!)
        this.playerManager.getConfiguration().setOutputFormat(StandardAudioDataFormats.DISCORD_PCM_S16_BE);
        this.playerManager.getConfiguration().setResamplingQuality(AudioConfiguration.ResamplingQuality.HIGH);
        // Pre-buffer 3000ms (3 seconds) to prevent buffer underrun and volume dipping/stuttering
        this.playerManager.setFrameBufferDuration(3000);
        // Increase parallel track loader pool for fast resolving
        this.playerManager.setItemLoaderThreadPoolSize(10);

        // 1. YouTube: OAuth / poToken / proxy / remote cipher ตามการตั้งค่า (ดู YoutubeSourceFactory)
        this.ytSwitch = new SwitchableYoutubeSource(
                YoutubeSourceFactory.create(plugin.getBoomboxConfig(), plugin.getLogger()));
        playerManager.registerSourceManager(ytSwitch);

        // 2. Register Resilient SoundCloud source manager (supports modern HLS Opus & MP3)
        ResilientSoundCloudFormatHandler scFormatHandler = new ResilientSoundCloudFormatHandler();
        SoundCloudAudioSourceManager scSource = SoundCloudAudioSourceManager.builder()
            .withAllowSearch(true)
            .withFormatHandler(scFormatHandler)
            .build();
        scFormatHandler.setSourceManager(scSource);

        // Inject resilient CDN filter to prevent Lavaplayer from appending client_id to .soundcloud.cloud presigned URLs (which causes 403)
        try {
            Field himField = SoundCloudAudioSourceManager.class.getDeclaredField("httpInterfaceManager");
            himField.setAccessible(true);
            HttpInterfaceManager him = (HttpInterfaceManager) himField.get(scSource);

            Field trackerField = SoundCloudAudioSourceManager.class.getDeclaredField("clientIdTracker");
            trackerField.setAccessible(true);
            SoundCloudClientIdTracker tracker = (SoundCloudClientIdTracker) trackerField.get(scSource);

            if (him != null && tracker != null) {
                him.setHttpContextFilter(new ResilientSoundCloudHttpContextFilter(tracker));
                plugin.getLogger().info("[Boombox] Resilient SoundCloud CDN filter successfully injected.");
            }
        } catch (Throwable t) {
            plugin.getLogger().warning("[Boombox] Could not inject resilient SoundCloud filter: " + t.getMessage());
        }

        playerManager.registerSourceManager(scSource);

        // 3. Register all other remote sources, excluding the old deprecated YouTube & SoundCloud sources
        // ไม่ลงทะเบียน HttpAudioSourceManager ตัวเดิม (เข้า URL ภายในได้ = SSRF) และไม่ลงทะเบียน local source
        // (เล่นไฟล์บนดิสก์เซิร์ฟเวอร์ได้) ส่วนลิงก์ตรงใช้ตัวที่บล็อก IP ภายในแทน เมื่อเปิด sources.direct-url
        AudioSourceManagers.registerRemoteSources(playerManager,
            com.sedmelluq.discord.lavaplayer.source.youtube.YoutubeAudioSourceManager.class,
            com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudAudioSourceManager.class,
            com.sedmelluq.discord.lavaplayer.source.http.HttpAudioSourceManager.class
        );
        if (plugin.getBoomboxConfig().isDirectUrlEnabled()) {
            playerManager.registerSourceManager(new com.hana.boombox.audio.resolvers.SafeHttpAudioSourceManager());
            plugin.getLogger().info("[Boombox] Direct URL playback enabled (internal addresses blocked).");
        }

        // 4. Pre-warm SoundCloud Client ID, YouTube Cipher, and Native Decoders in background thread
        plugin.getTasks().async(() -> {
            try {
                long t0 = System.currentTimeMillis();
                String clientId = scSource.getClientId();
                long elapsed = System.currentTimeMillis() - t0;
                plugin.getLogger().info("[Boombox] SoundCloud client ID warmed up: " + clientId + " (" + elapsed + "ms)");
            } catch (Throwable t) {
                plugin.getLogger().warning("[Boombox] SoundCloud pre-warm warning: " + t.getMessage());
            }

            try {
                long t0 = System.currentTimeMillis();
                YoutubeAudioSourceManager yt = ytSwitch.current();
                try (com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface httpInterface = yt.getInterface()) {
                    yt.getCipherManager().getCachedPlayerScript(httpInterface);
                }
                long elapsed = System.currentTimeMillis() - t0;
                plugin.getLogger().info("[Boombox] YouTube player script warmed up (" + elapsed + "ms)");
            } catch (Throwable t) {
                plugin.getLogger().fine("[Boombox] YouTube pre-warm notice: " + t.getMessage());
            }

            try {
                com.sedmelluq.discord.lavaplayer.natives.ConnectorNativeLibLoader.loadConnectorLibrary();
                plugin.getLogger().info("[Boombox] Native audio libraries warmed up successfully.");
            } catch (Throwable t) {
                plugin.getLogger().warning("[Boombox] Audio engine pre-warm warning: " + t.getMessage());
            }
        });

    }

    /** สร้างเซสชันของผู้เล่น (ต้องเรียกบนเธรดของผู้เล่นนั้น) */
    public PlayerBoomboxSession getOrCreateSession(Player player) {
        PlayerBoomboxSession session = activeSessions.computeIfAbsent(player.getUniqueId(),
                uuid -> new PlayerBoomboxSession(plugin, uuid, playerManager.createPlayer()));
        session.start(player);
        return session;
    }

    public PlayerBoomboxSession getSession(UUID uuid) {
        return activeSessions.get(uuid);
    }

    public PlayerBoomboxSession getSessionIfExists(UUID uuid) {
        return activeSessions.get(uuid);
    }

    public java.util.Collection<PlayerBoomboxSession> getSessions() {
        return activeSessions.values();
    }

    public int countPlaying() {
        int n = 0;
        for (PlayerBoomboxSession s : activeSessions.values()) if (s.isPlaying()) n++;
        return n;
    }

    public long youtubeBlockRemainingMillis() {
        return youtubeBlock.remainingMillis();
    }

    /** ระยะเสียงของผู้เล่น: ที่ตั้งไว้เอง หรือค่าเริ่มต้น แล้วจำกัดตามสิทธิ์ของแรงก์ */
    public float getPlayerRadius(UUID uuid) {
        Float saved = plugin.getSettings().get(uuid).getRadius();
        float radius = saved != null ? saved : (float) plugin.getBoomboxConfig().getDefaultRadius();
        return Math.min(radius, maxRadiusFor(Bukkit.getPlayer(uuid)));
    }

    /** ระยะสูงสุดที่ผู้เล่นคนนี้ตั้งได้ (permission hanaboombox.limit.radius.N ไม่เกิน max-radius) */
    public float maxRadiusFor(Player player) {
        double cap = plugin.getBoomboxConfig().getMaxRadius();
        if (player == null) return (float) cap;
        return (float) Math.min(cap, com.hana.boombox.util.PermissionLimits.radius(player, cap));
    }

    public void setPlayerRadius(UUID uuid, float radius) {
        float minRadius = (float) plugin.getBoomboxConfig().getMinRadius();
        float maxCap = maxRadiusFor(Bukkit.getPlayer(uuid));
        float capped = (radius <= 0.0f && minRadius <= 0.0f) ? 0.0f : Math.min(Math.max(minRadius, radius), maxCap);
        plugin.getSettings().get(uuid).setRadius(capped);
        plugin.getSettings().markDirty();
        PlayerBoomboxSession session = activeSessions.get(uuid);
        if (session != null) {
            session.applyRadius(capped);
        }
    }

    public boolean isYoutubeBlocked() {
        return youtubeBlock.isBlocked();
    }

    /** จำว่า YouTube บล็อก IP นี้อยู่ แล้วชวนแอดมินทำ OAuth (ถ้ายังไม่ได้ทำ) */
    public void markYoutubeBlocked() {
        if (youtubeBlock.markBlocked()) {
            plugin.getLogger().warning("[Boombox] YouTube is blocking this server's IP. YouTube songs will be played"
                    + " from SoundCloud for the next " + (YoutubeBlockTracker.DEFAULT_BLOCK_MILLIS / 60000) + " minutes.");
            promptAdminsForOauth();
        }
    }

    public void markYoutubeWorking() {
        youtubeBlock.clear();
    }

    private boolean hasOauthToken() {
        String token = plugin.getBoomboxConfig().getYoutubeOauthRefreshToken();
        return token != null && !token.isEmpty();
    }

    /** แจ้งแอดมินที่ออนไลน์ให้กดปลดล็อก YouTube ได้ในคลิกเดียว (ไม่เกินทุก 6 ชั่วโมง) */
    private void promptAdminsForOauth() {
        if (hasOauthToken() || !plugin.getBoomboxConfig().isYoutubeOauthAutoPrompt()) return;
        long now = System.currentTimeMillis();
        if (now - lastOauthPromptTime < OAUTH_PROMPT_INTERVAL_MS) return;
        lastOauthPromptTime = now;

        plugin.getLogger().warning("[Boombox] Fix permanently: type /boombox oauth (in game or console) and sign in"
                + " with a spare Google account. No restart needed.");
        plugin.getTasks().global(() -> {
            Lang lang = plugin.getLang();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.hasPermission("hanaboombox.admin")) continue;
                Component button = lang.get(p, "admin.youtube-unlock-button")
                        .clickEvent(ClickEvent.runCommand("/boombox oauth"))
                        .hoverEvent(HoverEvent.showText(lang.get(p, "admin.youtube-unlock-hover")));
                lang.send(p, "admin.youtube-blocked");
                p.sendMessage(Component.text("  ").append(button));
            }
        });
    }

    /**
     * เพลง YouTube เล่นไม่ได้ (ถูกบล็อก หรือ YouTube ถูกจำกัดอยู่) → หาเพลงเดียวกันใน SoundCloud แล้วเล่นแทน
     * @return true ถ้าเริ่มหาแหล่งสำรองแล้ว
     */
    public boolean playYoutubeTrackFromFallback(PlayerBoomboxSession session, AudioTrack track) {
        if (track == null || !plugin.getBoomboxConfig().isYoutubeAutoFallback()
                || !plugin.getBoomboxConfig().isSoundcloudEnabled()) {
            return false;
        }
        Player player = Bukkit.getPlayer(session.getPlayerUuid());
        if (player == null || !player.isOnline()) return false;
        String author = track.getInfo().author == null ? "" : track.getInfo().author.replace(" - Topic", "");
        String phrase = (track.getInfo().title + " " + author).trim();
        return tryPlatformFallback(player, "ytsearch:" + phrase, session, session.nextRequestId(), "youtube blocked");
    }

    public static boolean isYoutubeTrack(AudioTrack track) {
        if (track == null) return false;
        if (track.getSourceManager() instanceof YoutubeAudioSourceManager) return true;
        String uri = track.getInfo().uri;
        return uri != null && (uri.contains("youtube.com/") || uri.contains("youtu.be/"));
    }

    public void loadAndPlay(Player player, String rawInput) {
        PlayerBoomboxSession session = getOrCreateSession(player);
        session.prepareForPlayback();
        Lang lang = plugin.getLang();

        plugin.getTasks().async(() -> {
            try {
                String query = rawInput.trim();

                // ถ้าไม่ใช่ URL ให้ค้นหาจากแหล่งที่เปิดไว้ (YouTube ก่อน ถ้าปิดไว้ใช้ SoundCloud แทน)
                if (!query.startsWith("http://") && !query.startsWith("https://")) {
                    query = "ytsearch:" + query;
                }
                query = applySearchBackendToggles(query);
                if (query == null) {
                    lang.send(player, "playback.source-disabled", Lang.p("source", "YouTube / SoundCloud"));
                    return;
                }

                if (PlatformResolver.isShortLink(query)) {
                    lang.send(player, "playback.short-link");
                }

                PlatformResolver.PlatformType platform = PlatformResolver.detectPlatform(query);

                // Check enabled status
                if (!isPlatformEnabled(platform, query)) {
                    lang.send(player, "playback.source-disabled", Lang.p("source", platform.name()));
                    return;
                }

                // Notify resolving status for external platforms
                if (platform != PlatformResolver.PlatformType.STANDARD && 
                    platform != PlatformResolver.PlatformType.BANDCAMP && 
                    platform != PlatformResolver.PlatformType.SOUNDCLOUD) {
                    lang.send(player, "playback.resolving", Lang.p("platform", platform.name()));
                }

                String resolvedQuery = PlatformResolver.resolveSearchQuery(query);
                if (resolvedQuery == null) {
                    lang.send(player, "playback.invalid-url");
                    return;
                }
                // ตัวแปลงลิงก์ (Spotify/Deezer/Bilibili ฯลฯ) อาจคืน ytsearch:/scsearch: → เคารพการเปิด/ปิดแหล่งด้วย
                resolvedQuery = applySearchBackendToggles(resolvedQuery);
                if (resolvedQuery == null) {
                    lang.send(player, "playback.source-disabled", Lang.p("source", "YouTube / SoundCloud"));
                    return;
                }

                final String finalQuery = resolvedQuery;
                final long requestId = session.nextRequestId();

                // YouTube บล็อกอยู่ → ไปหาจาก SoundCloud เลย ไม่ต้องรอ client ทุกตัวล้มเหลว
                if (isYoutubeBlocked() && isYouTubeQuery(finalQuery)
                        && tryPlatformFallback(player, finalQuery, session, requestId, "youtube blocked")) {
                    return;
                }
                plugin.getLogger().info("[Boombox] Resolving audio item for " + player.getName() + ": " + finalQuery);

                playerManager.loadItemOrdered(session, finalQuery, new AudioLoadResultHandler() {
                    @Override
                    public void trackLoaded(AudioTrack track) {
                        plugin.getLogger().info("[Boombox] Track loaded successfully: " + track.getInfo().title + " (" + track.getDuration() + "ms)");
                        plugin.getTasks().entity(player, () -> {
                            if (session.isRequestCancelled(requestId)) {
                                plugin.getLogger().info("[Boombox] Request #" + requestId + " was cancelled, discarding track.");
                                return;
                            }
                            session.queue(track);
                        });
                    }

                    @Override
                    public void playlistLoaded(AudioPlaylist playlist) {
                        plugin.getLogger().info("[Boombox] Playlist loaded: " + playlist.getName() + " (" + playlist.getTracks().size() + " tracks)");
                        plugin.getTasks().entity(player, () -> {
                            if (session.isRequestCancelled(requestId)) return;
                            if (playlist.isSearchResult()) {
                                if (!playlist.getTracks().isEmpty()) {
                                    session.queue(playlist.getTracks().get(0));
                                } else {
                                    lang.send(player, "playback.no-results");
                                }
                            } else {
                                int added = enqueueTracks(session, playlist.getTracks());
                                lang.send(player, "playback.playlist-queued",
                                        Lang.p("name", playlist.getName()), Lang.p("count", added));
                            }
                        });
                    }

                    @Override
                    public void noMatches() {
                        plugin.getLogger().warning("[Boombox] No matches found for query: " + finalQuery);
                        if (!plugin.isEnabled() || session.isRequestCancelled(requestId)) return;
                        if (tryPlatformFallback(player, finalQuery, session, requestId, "no matches")) return;
                        lang.send(player, "playback.no-results");
                    }

                    @Override
                    public void loadFailed(FriendlyException exception) {
                        String error = exception.getMessage() != null ? exception.getMessage() : "Unknown error";
                        plugin.getLogger().severe("[Boombox] Load failed for query " + finalQuery + ": " + error);
                        if (isYouTubeQuery(finalQuery) && YoutubeBlockTracker.isBlockError(exception)) {
                            markYoutubeBlocked();
                        }
                        if (!plugin.isEnabled() || session.isRequestCancelled(requestId)) return;
                        if (tryPlatformFallback(player, finalQuery, session, requestId, error)) return;
                        lang.send(player, "playback.load-failed", Lang.p("reason", firstLine(error)));
                    }
                });
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Boombox] Unexpected error in loadAndPlay for " + player.getName(), t);
                lang.send(player, "playback.load-failed", Lang.p("reason", t.getMessage() != null ? firstLine(t.getMessage()) : "-"));
            }
        });
    }

    /** เพิ่มหลายเพลงเข้าคิว (ตามขีดจำกัดของผู้เล่น) และเริ่มเล่นถ้ายังไม่มีเพลง @return จำนวนที่เพิ่มได้ */
    public int enqueueTracks(PlayerBoomboxSession session, List<AudioTrack> tracks) {
        if (tracks.isEmpty()) return 0;
        session.prepareForPlayback();
        List<AudioTrack> pending = new ArrayList<>(tracks);
        int added = 0;
        if (session.getAudioPlayer().getPlayingTrack() == null) {
            session.play(pending.remove(0));
            added++;
        }
        added += session.getTrackQueue().enqueueAll(pending, session.queueLimit());
        return added;
    }

    /**
     * ค้นหาเพลง (ไม่เล่น) แล้วส่งผลลัพธ์สูงสุด limit รายการให้ callback บนเธรดของผู้เล่น
     * รายการว่าง = ไม่พบ
     */
    public void search(Player player, String text, int limit, Consumer<List<AudioTrack>> callback) {
        var cfg = plugin.getBoomboxConfig();
        String query = com.hana.boombox.audio.resolvers.SearchBackendRouter.searchPrefix(cfg.isYoutubeEnabled() && !isYoutubeBlocked(),
                cfg.isSoundcloudEnabled()) ;
        if (query == null) {
            plugin.getLang().send(player, "playback.source-disabled", Lang.p("source", "YouTube / SoundCloud"));
            return;
        }
        playerManager.loadItem(query + text.trim(), new AudioLoadResultHandler() {
            @Override public void trackLoaded(AudioTrack track) { deliver(List.of(track)); }
            @Override public void playlistLoaded(AudioPlaylist playlist) {
                List<AudioTrack> all = playlist.getTracks();
                deliver(all.subList(0, Math.min(limit, all.size())));
            }
            @Override public void noMatches() { deliver(List.of()); }
            @Override public void loadFailed(FriendlyException e) {
                if (isYouTubeQuery(query) && YoutubeBlockTracker.isBlockError(e)) markYoutubeBlocked();
                deliver(List.of());
            }
            private void deliver(List<AudioTrack> result) {
                List<AudioTrack> copy = List.copyOf(result);
                plugin.getTasks().entity(player, () -> callback.accept(copy));
            }
        });
    }

    /** โหลดรายการลิงก์เพลง (เช่น จากเพลย์ลิสต์ที่บันทึกไว้) ตามลำดับเดิม ลิงก์ที่โหลดไม่ได้จะถูกข้าม */
    public void loadUris(Player player, List<String> uris, Consumer<List<AudioTrack>> callback) {
        AudioTrack[] slots = new AudioTrack[uris.size()];
        java.util.concurrent.atomic.AtomicInteger remaining = new java.util.concurrent.atomic.AtomicInteger(uris.size());
        if (uris.isEmpty()) {
            callback.accept(List.of());
            return;
        }
        for (int i = 0; i < uris.size(); i++) {
            final int index = i;
            playerManager.loadItem(uris.get(i), new AudioLoadResultHandler() {
                @Override public void trackLoaded(AudioTrack track) { done(track); }
                @Override public void playlistLoaded(AudioPlaylist playlist) {
                    done(playlist.getTracks().isEmpty() ? null : playlist.getTracks().get(0));
                }
                @Override public void noMatches() { done(null); }
                @Override public void loadFailed(FriendlyException e) { done(null); }
                private void done(AudioTrack track) {
                    slots[index] = track;
                    if (remaining.decrementAndGet() == 0) {
                        List<AudioTrack> out = new ArrayList<>();
                        for (AudioTrack t : slots) if (t != null) out.add(t);
                        plugin.getTasks().entity(player, () -> callback.accept(out));
                    }
                }
            });
        }
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        int nl = text.indexOf('\n');
        return nl >= 0 ? text.substring(0, nl).trim() : text.trim();
    }

    /**
     * เมื่อ YouTube โหลดไม่ได้ (ถูกบล็อกบอท / ข้อจำกัด IP) ให้ดึงชื่อเพลงแล้วค้นหาใน SoundCloud แทน
     * @return true หากเริ่ม fallback แล้ว (ไม่ควรส่งข้อความ error เดิมซ้ำอีก)
     */
    private boolean tryPlatformFallback(Player player, String query, PlayerBoomboxSession session,
                                        long requestId, String reason) {
        if (!plugin.isEnabled() || session.isStopped() || session.isRequestCancelled(requestId)) return false;
        if (!plugin.getBoomboxConfig().isYoutubeAutoFallback()) return false;

        String phrase = resolveFallbackPhrase(query);
        if (phrase == null || phrase.isEmpty()) return false;

        List<String> backends = new ArrayList<>();
        if (query.startsWith("scsearch:")) {
            if (plugin.getBoomboxConfig().isYoutubeEnabled()) backends.add("ytsearch:");
        } else if (isYouTubeQuery(query)) {
            if (plugin.getBoomboxConfig().isSoundcloudEnabled()) backends.add("scsearch:");
        } else {
            if (plugin.getBoomboxConfig().isSoundcloudEnabled()) backends.add("scsearch:");
            if (plugin.getBoomboxConfig().isYoutubeEnabled()) backends.add("ytsearch:");
        }
        if (backends.isEmpty()) return false;

        List<String> queries = new ArrayList<>();
        for (String backend : backends) {
            for (String p : buildFallbackPhrases(phrase)) {
                String q = backend + p;
                if (!queries.contains(q)) queries.add(q);
            }
        }

        plugin.getLogger().warning("[Boombox] " + reason + " - fallback: " + queries.get(0));
        plugin.getLang().send(player, "playback.fallback");
        runSearchChain(player, session, phrase, queries, 0, null, -1.0);
        return true;
    }

    /** ดึงชื่อเพลงจาก query หรือจากลิงก์เพื่อไปค้นหาต่อ */
    private String resolveFallbackPhrase(String query) {
        if (query == null) return null;
        String q = query.trim();
        if (q.isEmpty()) return null;
        for (String prefix : new String[]{"ytsearch:", "ytmsearch:", "scsearch:"}) {
            if (q.startsWith(prefix)) {
                String text = q.substring(prefix.length()).trim();
                return text.isEmpty() ? null : text;
            }
        }
        if (q.startsWith("http://") || q.startsWith("https://")) {
            String title = isYouTubeQuery(q)
                    ? PlatformResolver.fetchYoutubeOembedTitle(q)
                    : PlatformResolver.fetchOembedTitle(q);
            return title == null ? null : title.trim();
        }
        return q;
    }

    private boolean isYouTubeQuery(String query) {
        if (query == null) return false;
        String q = query.toLowerCase(java.util.Locale.ROOT);
        return q.startsWith("ytsearch:") || q.startsWith("ytmsearch:")
                || q.contains("youtube.com") || q.contains("youtu.be");
    }

    public void loadFallbackSoundCloud(Player player, String rawQuery, PlayerBoomboxSession session) {
        if (!plugin.isEnabled()) return;
        if (session.isStopped()) {
            session.onFallbackFailed();
            return;
        }
        List<String> queries = new ArrayList<>();
        for (String phrase : buildFallbackPhrases(rawQuery)) {
            queries.add("scsearch:" + phrase);
        }
        runSearchChain(player, session, rawQuery, queries, 0, null, -1.0);
    }

    /** สร้างคำค้นหาหลายรูปแบบ เรียงจากแม่นยำที่สุดไปหาแบบกว้าง */
    private List<String> buildFallbackPhrases(String raw) {
        List<String> list = new ArrayList<>();
        String base = raw == null ? "" : raw;

        // 1. เก็บชื่อเพลง/ศิลปินไว้ให้ครบ (คงวงเล็บ เช่น feat. / remix ไว้) ตัดเฉพาะคำโปรโมท
        String precise = base
            .replaceAll("(?i)\\[[^\\]]*\\]", " ")
            .replaceAll("(?i)\\b(official|music|video|mv|lyrics|visualizer|audio|hd|4k|full|teaser|clip)\\b", " ")
            .replaceAll("\\(\\s*\\)", " ")
            .replaceAll("\\s+", " ")
            .trim();
        addCandidate(list, precise);

        // 2. ตัดเครื่องหมายวรรคตอนออก แต่ยังเก็บอักษรทุกภาษา (ญี่ปุ่น/เกาหลี/ไทย)
        String unicode = base
            .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
        addCandidate(list, unicode);

        // 3. แบบเดิม (ตัดวงเล็บ + คำโปรโมท + เฉพาะ a-z ก-๙)
        String simple = base
            .replaceAll("(?i)\\[.*?\\]|\\(.*?\\)", " ")
            .replaceAll("(?i)\\b(hd|4k|official|music video|mv|lyrics|full|audio|ost|soundtrack|version)\\b", " ")
            .replaceAll("[^a-zA-Z0-9ก-๙\\s]", " ")
            .replaceAll("\\s+", " ")
            .trim();
        addCandidate(list, simple);
        addCandidate(list, base);
        return list;
    }

    private void addCandidate(List<String> list, String value) {
        if (value == null) return;
        String v = value.trim();
        if (!v.isEmpty() && !list.contains(v)) {
            list.add(v);
        }
    }

    /** ไล่ค้นหาทีละรูปแบบ แล้วเลือกเพลงที่ชื่อใกล้เคียงต้นฉบับที่สุด */
    private void runSearchChain(Player player, PlayerBoomboxSession session, String target,
                                List<String> queries, int index, AudioTrack best, double bestScore) {
        if (!plugin.isEnabled()) return;
        if (session.isStopped() || index >= queries.size()) {
            finishFallback(player, session, best, bestScore);
            return;
        }

        final long requestId = session.nextRequestId();
        final AudioTrack[] bestHolder = {best};
        final double[] scoreHolder = {bestScore};
        String query = queries.get(index);

        playerManager.loadItemOrdered(session, query, new AudioLoadResultHandler() {
            @Override
            public void trackLoaded(AudioTrack track) {
                evaluate(track);
            }

            @Override
            public void playlistLoaded(AudioPlaylist playlist) {
                AudioTrack pick = null;
                double top = -1.0;
                for (AudioTrack t : playlist.getTracks()) {
                    double s = matchScore(target, t.getInfo().title + " " + t.getInfo().author);
                    if (s > top) {
                        top = s;
                        pick = t;
                    }
                }
                evaluateWithScore(pick, top);
            }

            @Override
            public void noMatches() {
                next();
            }

            @Override
            public void loadFailed(FriendlyException exception) {
                next();
            }

            private void evaluate(AudioTrack track) {
                evaluateWithScore(track, matchScore(target,
                        track.getInfo().title + " " + track.getInfo().author));
            }

            private void evaluateWithScore(AudioTrack track, double score) {
                if (!plugin.isEnabled()) return;
                if (session.isStopped() || session.isRequestCancelled(requestId)) {
                    session.onFallbackFailed();
                    return;
                }
                if (score > scoreHolder[0]) {
                    bestHolder[0] = track;
                    scoreHolder[0] = score;
                }
                // เจอเพลงที่ตรงพอ → เล่นเลย ไม่ต้องลองรูปแบบอื่น
                if (score >= 0.7) {
                    playBest();
                } else {
                    next();
                }
            }

            private void next() {
                if (!plugin.isEnabled()) return;
                if (session.isStopped() || session.isRequestCancelled(requestId)) {
                    session.onFallbackFailed();
                    return;
                }
                plugin.getTasks().async(() ->
                        runSearchChain(player, session, target, queries, index + 1,
                                bestHolder[0], scoreHolder[0]));
            }

            private void playBest() {
                plugin.getTasks().entity(player, () -> {
                    if (session.isStopped()) return;
                    if (bestHolder[0] != null) {
                        session.play(bestHolder[0], true);
                    } else {
                        notFound();
                    }
                });
            }

            private void notFound() {
                plugin.getLang().send(player, "playback.fallback-not-found");
                session.onFallbackFailed();
            }
        });
    }

    private void finishFallback(Player player, PlayerBoomboxSession session, AudioTrack best, double score) {
        plugin.getTasks().entity(player, () -> {
            if (session.isStopped()) return;
            if (best != null && score >= 0.35) {
                session.play(best, true);
            } else {
                plugin.getLang().send(player, "playback.fallback-not-found");
                session.onFallbackFailed();
            }
        });
    }

    /** วัดความคล้ายของชื่อเพลง (0-1) */
    private double matchScore(String target, String candidate) {
        Set<String> a = tokenize(target);
        Set<String> b = tokenize(candidate);
        if (a.isEmpty() || b.isEmpty()) return 0.0;
        int inter = 0;
        for (String token : a) {
            if (b.contains(token)) inter++;
        }
        double coverage = (double) inter / a.size();
        double jaccard = (double) inter / (a.size() + b.size() - inter);
        return coverage * 0.7 + jaccard * 0.3;
    }

    private Set<String> tokenize(String text) {
        String cleaned = text == null ? "" : text.toLowerCase(Locale.ROOT)
            .replaceAll("[^\\p{L}\\p{N}\\s]", " ")
            .replaceAll("(?i)\\b(official|music|video|mv|lyrics|visualizer|audio|hd|4k|full|teaser|clip)\\b", " ");
        Set<String> tokens = new HashSet<>();
        for (String part : cleaned.split("\\s+")) {
            if (part.length() > 1) {
                tokens.add(part);
            }
        }
        return tokens;
    }

    private boolean sleepWithShutdownCheck(long millis) {
        long waited = 0;
        while (waited < millis) {
            if (shuttingDown || !plugin.isEnabled()) return false;
            long step = Math.min(1000L, millis - waited);
            try {
                Thread.sleep(step);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
            waited += step;
        }
        return !shuttingDown && plugin.isEnabled();
    }

    public void startYoutubeOauth(CommandSender sender) {
        Lang lang = plugin.getLang();
        plugin.getTasks().async(() -> {
            try {
                YoutubeOauth2Handler oauth = ytSwitch.current().getOauth2Handler();
                if (oauth == null) {
                    lang.send(sender, "admin.oauth.unavailable");
                    return;
                }

                lang.send(sender, "admin.oauth.requesting");
                JsonBrowser deviceCodeData = oauth.fetchDeviceCode();
                if (deviceCodeData == null || deviceCodeData.isNull()) {
                    lang.send(sender, "admin.oauth.failed-code");
                    return;
                }

                String userCode = deviceCodeData.get("user_code").text();
                String verificationUrl = deviceCodeData.get("verification_url").text();
                String deviceCode = deviceCodeData.get("device_code").text();
                long expiresIn = deviceCodeData.get("expires_in").asLong(300);
                long interval = Math.max(5, deviceCodeData.get("interval").asLong(5));

                Component link = Component.text(verificationUrl, NamedTextColor.AQUA)
                        .decorate(TextDecoration.UNDERLINED)
                        .clickEvent(ClickEvent.openUrl(verificationUrl));
                Component code = Component.text(userCode, NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)
                        .clickEvent(ClickEvent.copyToClipboard(userCode));
                sender.sendMessage(lang.get(sender, "admin.oauth.header"));
                sender.sendMessage(lang.get(sender, "admin.oauth.step-1", Lang.c("link", link)));
                sender.sendMessage(lang.get(sender, "admin.oauth.step-2", Lang.c("code", code)));
                sender.sendMessage(lang.get(sender, "admin.oauth.step-3"));
                sender.sendMessage(lang.get(sender, "admin.oauth.waiting", Lang.p("minutes", Math.max(1, expiresIn / 60))));

                long expireTime = System.currentTimeMillis() + (expiresIn * 1000L);
                while (System.currentTimeMillis() < expireTime && !shuttingDown && plugin.isEnabled()) {
                    if (!sleepWithShutdownCheck(interval * 1000L)) return;
                    try {
                        JsonBrowser tokenResponse = oauth.fetchRefreshToken(deviceCode);
                        if (tokenResponse == null || tokenResponse.isNull()) continue;
                        String error = tokenResponse.get("error").text();
                        if ("authorization_pending".equals(error) || "slow_down".equals(error)) continue;
                        if (error != null && !error.isEmpty()) {
                            lang.send(sender, "admin.oauth.error", Lang.p("reason", error));
                            return;
                        }

                        String refreshToken = tokenResponse.get("refresh_token").text();
                        if (refreshToken != null && !refreshToken.isEmpty()) {
                            oauth.setRefreshToken(refreshToken, false);
                            markYoutubeWorking();
                            plugin.getTasks().global(() -> {
                                plugin.getConfig().set("youtube.oauth.enabled", true);
                                plugin.getConfig().set("youtube.oauth.refresh-token", refreshToken);
                                plugin.saveConfig();
                                plugin.getBoomboxConfig().load();
                                // สร้าง YouTube source ใหม่ให้ client ที่รองรับ OAuth ขึ้นก่อน แล้วสลับทันที
                                ytSwitch.swap(YoutubeSourceFactory.create(plugin.getBoomboxConfig(), plugin.getLogger()));
                                markYoutubeWorking();
                            });
                            lang.send(sender, "admin.oauth.success");
                            return;
                        }
                    } catch (Exception ignored) {}
                }
                if (!shuttingDown && plugin.isEnabled()) lang.send(sender, "admin.oauth.timeout");
            } catch (Exception e) {
                lang.send(sender, "admin.oauth.error", Lang.p("reason", String.valueOf(e.getMessage())));
            }
        });
    }

    public YoutubeAudioSourceManager getYtSource() {
        return ytSwitch.current();
    }

    /**
     * สลับคำค้นหา ytsearch:/scsearch: ไปยังแหล่งที่เปิดอยู่
     * @return query ที่ปรับแล้ว หรือ null ถ้าทั้ง YouTube และ SoundCloud ถูกปิด
     */
    private String applySearchBackendToggles(String query) {
        var cfg = plugin.getBoomboxConfig();
        return com.hana.boombox.audio.resolvers.SearchBackendRouter.route(
                query, cfg.isYoutubeEnabled(), cfg.isSoundcloudEnabled());
    }

    private boolean isPlatformEnabled(PlatformResolver.PlatformType platform, String query) {
        var cfg = plugin.getBoomboxConfig();
        return switch (platform) {
            case APPLE_MUSIC -> cfg.isAppleMusicEnabled();
            case BANDCAMP -> cfg.isBandcampEnabled();
            case DEEZER -> cfg.isDeezerEnabled();
            case BILIBILI -> cfg.isBilibiliEnabled();
            case NICONICO -> cfg.isNiconicoEnabled();
            case SOUNDCLOUD -> cfg.isSoundcloudEnabled();
            case SPOTIFY -> cfg.isSpotifyEnabled();
            // เดิมคืน true เสมอ ทำให้ sources.youtube: false ไม่มีผลกับลิงก์ YouTube
            case STANDARD -> !isYouTubeQuery(query) || cfg.isYoutubeEnabled();
        };
    }

    /** วาด BossBar ใหม่ (เช่น หลังเปลี่ยนภาษา) */
    public void refreshDisplays(UUID uuid) {
        PlayerBoomboxSession session = activeSessions.get(uuid);
        if (session != null) session.refreshBossBar();
    }

    public void handlePlayerSpeaking(UUID uuid) {
        PlayerBoomboxSession session = activeSessions.get(uuid);
        if (session != null) {
            session.notifySpeaking();
        }
    }

    public void removeSession(UUID uuid) {
        PlayerBoomboxSession session = activeSessions.remove(uuid);
        if (session != null) {
            session.destroy();
        }
    }

    public void stopNonAdminSessions() {
        for (Map.Entry<UUID, PlayerBoomboxSession> entry : activeSessions.entrySet()) {
            Player p = Bukkit.getPlayer(entry.getKey());
            if (p == null || (!p.isOp() && !p.hasPermission("hanaboombox.admin"))) {
                PlayerBoomboxSession session = entry.getValue();
                if (session != null && !session.isStopped()) {
                    session.stop(false);
                    if (p != null && p.isOnline()) {
                        plugin.getLang().send(p, "playback.stopped-by-admin");
                    }
                }
            }
        }
    }

    public void shutdown() {
        shuttingDown = true;
        for (PlayerBoomboxSession session : activeSessions.values()) {
            session.destroy();
        }
        activeSessions.clear();
        playerManager.shutdown();
    }
}
