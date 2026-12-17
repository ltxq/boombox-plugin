package com.hana.boombox.audio;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.resolvers.PlatformResolver;
import com.hana.boombox.audio.resolvers.ResilientSoundCloudFormatHandler;
import com.hana.boombox.audio.resolvers.ResilientSoundCloudHttpContextFilter;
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
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class AudioManager {

    private final HanaBoombox plugin;
    private final AudioPlayerManager playerManager;
    private final Map<UUID, PlayerBoomboxSession> activeSessions = new ConcurrentHashMap<>();
    private final Map<UUID, Float> playerRadiusSettings = new ConcurrentHashMap<>();
    private final File userDataFile;
    private final YamlConfiguration userDataConfig;
    private final YoutubeAudioSourceManager ytSource;
    private final java.util.concurrent.atomic.AtomicBoolean youtubeBlocked = new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicLong lastYoutubeFailureTime = new java.util.concurrent.atomic.AtomicLong(0);
    private BukkitTask tickTask;
    private BukkitTask oauthTask;
    private volatile boolean shuttingDown = false;

    public AudioManager(HanaBoombox plugin) {
        this.plugin = plugin;
        this.userDataFile = new File(plugin.getDataFolder(), "userdata.yml");
        this.userDataConfig = new YamlConfiguration();
        loadUserData();

        this.playerManager = new DefaultAudioPlayerManager();

        // Configure 48kHz Stereo 16-bit Big-Endian PCM format for Simple Voice Chat (matches 48000Hz exactly!)
        this.playerManager.getConfiguration().setOutputFormat(StandardAudioDataFormats.DISCORD_PCM_S16_BE);
        this.playerManager.getConfiguration().setResamplingQuality(AudioConfiguration.ResamplingQuality.HIGH);
        // Pre-buffer 3000ms (3 seconds) to prevent buffer underrun and volume dipping/stuttering
        this.playerManager.setFrameBufferDuration(3000);
        // Increase parallel track loader pool for fast resolving
        this.playerManager.setItemLoaderThreadPoolSize(10);

        // 1. Register modern YouTube source manager with resilient InnerTube clients
        // TV HTML5 Simply and Android VR are the most reliable datacenter bypass clients (NO OAuth, NO cipher/base.js issues)
        this.ytSource = new YoutubeAudioSourceManager(
            true,
            new TvHtml5Simply(),
            new AndroidVr(),
            new WebEmbedded(),
            new Ios(),
            new Music(),
            new Web(),
            new Tv()
        );
        this.ytSource.setCipherManager(new dev.lavalink.youtube.cipher.ResilientYoutubeCipherManager());

        // Allow automatic fallback between clients on stream drops at ANY position
        try {
            dev.lavalink.youtube.track.YoutubeAudioTrack.BAD_STREAM_POSITION_THRESHOLD_MS = Long.MAX_VALUE;
        } catch (Throwable ignored) {}

        if (plugin.getBoomboxConfig().isYoutubeOauthEnabled()) {
            String refreshToken = plugin.getBoomboxConfig().getYoutubeOauthRefreshToken();
            ytSource.useOauth2(refreshToken != null && !refreshToken.isEmpty() ? refreshToken : null, false);
            plugin.getLogger().info("[Boombox] YouTube OAuth2 enabled to bypass datacenter IP restrictions.");
        }

        playerManager.registerSourceManager(ytSource);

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
        AudioSourceManagers.registerRemoteSources(playerManager, 
            com.sedmelluq.discord.lavaplayer.source.youtube.YoutubeAudioSourceManager.class,
            com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudAudioSourceManager.class
        );
        AudioSourceManagers.registerLocalSource(playerManager);

        // 4. Pre-warm SoundCloud Client ID, YouTube Cipher, and Native Decoders in background thread
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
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
                try (com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface httpInterface = ytSource.getInterface()) {
                    ytSource.getCipherManager().getCachedPlayerScript(httpInterface);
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

        startTickTask();
    }

    private void startTickTask() {
        this.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!plugin.getVoiceChatIntegration().isAvailable()) return;

            for (PlayerBoomboxSession session : activeSessions.values()) {
                session.tick(plugin.getVoiceChatIntegration().getServerApi());
            }
        }, 1L, 1L);
    }

    public PlayerBoomboxSession getOrCreateSession(Player player) {
        return activeSessions.computeIfAbsent(player.getUniqueId(), uuid -> {
            PlayerBoomboxSession session = new PlayerBoomboxSession(plugin, uuid, playerManager.createPlayer());
            if (plugin.getVoiceChatIntegration().isAvailable()) {
                session.initVoiceChannel(plugin.getVoiceChatIntegration().getServerApi());
            }
            return session;
        });
    }

    public PlayerBoomboxSession getSession(UUID uuid) {
        return activeSessions.get(uuid);
    }

    public float getPlayerRadius(UUID uuid) {
        return playerRadiusSettings.getOrDefault(uuid, (float) plugin.getBoomboxConfig().getDefaultRadius());
    }

    public void setPlayerRadius(UUID uuid, float radius) {
        float minRadius = (float) plugin.getBoomboxConfig().getMinRadius();
        float maxCap = (float) plugin.getBoomboxConfig().getMaxRadius();
        float capped = (radius <= 0.0f && minRadius <= 0.0f) ? 0.0f : Math.min(Math.max(minRadius, radius), maxCap);
        playerRadiusSettings.put(uuid, capped);
        saveUserRadius(uuid, capped);
        PlayerBoomboxSession session = activeSessions.get(uuid);
        if (session != null) {
            session.applyRadius(capped);
        }
    }

    private void loadUserData() {
        if (!userDataFile.exists()) {
            return;
        }
        try {
            userDataConfig.load(userDataFile);
            for (String key : userDataConfig.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    float r = (float) userDataConfig.getDouble(key);
                    playerRadiusSettings.put(uuid, r);
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Could not load userdata.yml: " + e.getMessage());
        }
    }

    private void saveUserRadius(UUID uuid, float radius) {
        if (!plugin.isEnabled()) return;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            synchronized (userDataConfig) {
                try {
                    userDataConfig.set(uuid.toString(), radius);
                    userDataConfig.save(userDataFile);
                } catch (Exception e) {
                    plugin.getLogger().warning("Could not save userdata.yml: " + e.getMessage());
                }
            }
        });
    }

    public boolean isYoutubeBlocked() {
        return false;
    }

    public void markYoutubeBlocked() {
        // Multi-client engine automatically selects working mobile/VR endpoints
    }

    public void markYoutubeWorking() {
        youtubeBlocked.set(false);
    }

    public void loadAndPlay(Player player, String rawInput) {
        PlayerBoomboxSession session = getOrCreateSession(player);
        session.prepareForPlayback();
        if (plugin.getVoiceChatIntegration().isAvailable()) {
            session.initVoiceChannel(plugin.getVoiceChatIntegration().getServerApi());
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                String query = rawInput.trim();

                // ถ้าไม่ใช่ URL ให้ค้นหาจากแหล่งที่เปิดไว้ (YouTube ก่อน ถ้าปิดไว้ใช้ SoundCloud แทน)
                if (!query.startsWith("http://") && !query.startsWith("https://")) {
                    query = "ytsearch:" + query;
                }
                query = applySearchBackendToggles(query);
                if (query == null) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("error-source-disabled", Map.of("source", "YOUTUBE/SOUNDCLOUD")));
                    return;
                }

                // If short link, inform player
                if (PlatformResolver.isShortLink(query)) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§7กำลังขยายลิงก์ย่อ (Short Link)...");
                }

                PlatformResolver.PlatformType platform = PlatformResolver.detectPlatform(query);

                // Check enabled status
                if (!isPlatformEnabled(platform, query)) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("error-source-disabled", Map.of("source", platform.name())));
                    return;
                }

                // Notify resolving status for external platforms
                if (platform != PlatformResolver.PlatformType.STANDARD && 
                    platform != PlatformResolver.PlatformType.BANDCAMP && 
                    platform != PlatformResolver.PlatformType.SOUNDCLOUD) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§7กำลังค้นหาข้อมูลเพลงจาก §f" + platform.name() + "§7...");
                }

                String resolvedQuery = PlatformResolver.resolveSearchQuery(query);
                if (resolvedQuery == null) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("error-invalid-url", null));
                    return;
                }
                // ตัวแปลงลิงก์ (Spotify/Deezer/Bilibili ฯลฯ) อาจคืน ytsearch:/scsearch: → เคารพการเปิด/ปิดแหล่งด้วย
                resolvedQuery = applySearchBackendToggles(resolvedQuery);
                if (resolvedQuery == null) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("error-source-disabled", Map.of("source", "YOUTUBE/SOUNDCLOUD")));
                    return;
                }

                final String finalQuery = resolvedQuery;
                final long requestId = session.nextRequestId();
                plugin.getLogger().info("[Boombox] Resolving audio item for " + player.getName() + ": " + finalQuery);

                playerManager.loadItemOrdered(session, finalQuery, new AudioLoadResultHandler() {
                    @Override
                    public void trackLoaded(AudioTrack track) {
                        plugin.getLogger().info("[Boombox] Track loaded successfully: " + track.getInfo().title + " (" + track.getDuration() + "ms)");
                        if (!plugin.isEnabled()) return;
                        Bukkit.getScheduler().runTask(plugin, () -> {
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
                        if (!plugin.isEnabled()) return;
                        Bukkit.getScheduler().runTask(plugin, () -> {
                            if (session.isRequestCancelled(requestId)) return;
                            if (playlist.isSearchResult()) {
                                if (!playlist.getTracks().isEmpty()) {
                                    session.queue(playlist.getTracks().get(0));
                                } else {
                                    player.sendMessage(plugin.getBoomboxConfig().getMessage("error-load-failed", Map.of("error", "ไม่พบผลลัพธ์การค้นหา")));
                                }
                            } else {
                                int max = plugin.getBoomboxConfig().getMaxQueueSize();
                                int added = session.getTrackQueue().enqueueAll(playlist.getTracks(), max);
                                if (session.getAudioPlayer().getPlayingTrack() == null && !playlist.getTracks().isEmpty()) {
                                    session.play(session.getTrackQueue().nextTrack());
                                }
                                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) +
                                        "§aเพิ่ม Playlist §f" + playlist.getName() + " §aเข้าคิวสำเร็จ (" + added + " เพลง)");
                            }
                        });
                    }

                    @Override
                    public void noMatches() {
                        plugin.getLogger().warning("[Boombox] No matches found for query: " + finalQuery);
                        if (!plugin.isEnabled() || session.isRequestCancelled(requestId)) return;
                        if (tryPlatformFallback(player, finalQuery, session, requestId, "no matches")) return;
                        sendMessageSafe(player, plugin.getBoomboxConfig().getMessage("error-invalid-url", null));
                    }

                    @Override
                    public void loadFailed(FriendlyException exception) {
                        String error = exception.getMessage() != null ? exception.getMessage() : "Unknown error";
                        plugin.getLogger().severe("[Boombox] Load failed for query " + finalQuery + ": " + error);
                        if (!plugin.isEnabled() || session.isRequestCancelled(requestId)) return;
                        if (tryPlatformFallback(player, finalQuery, session, requestId, error)) return;
                        sendMessageSafe(player, plugin.getBoomboxConfig().getMessage(
                                "error-load-failed", Map.of("error", error)));
                    }
                });
            } catch (Throwable t) {
                plugin.getLogger().log(java.util.logging.Level.SEVERE, "[Boombox] Unexpected error in loadAndPlay for " + player.getName(), t);
                player.sendMessage(plugin.getBoomboxConfig().getMessage("error-load-failed", Map.of("error", t.getMessage() != null ? t.getMessage() : "Error")));
            }
        });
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
        sendMessageSafe(player, plugin.getBoomboxConfig().getMessage("youtube-fallback", null));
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

    /** ส่งข้อความไปยังผู้เล่นโดยปลอดภัยแม้เซิร์ฟเวอร์กำลังปิด */
    private void sendMessageSafe(Player player, String message) {
        if (!plugin.isEnabled() || player == null || !player.isOnline() || message == null) return;
        Runnable task = () -> {
            if (plugin.isEnabled() && player.isOnline()) {
                player.sendMessage(message);
            }
        };
        if (Bukkit.isPrimaryThread()) {
            task.run();
        } else {
            try {
                Bukkit.getScheduler().runTask(plugin, task);
            } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {
                // เซิร์ฟเวอร์ปิดแล้ว ละทิ้งข้อความ
            }
        }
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
                Bukkit.getScheduler().runTaskAsynchronously(plugin, () ->
                        runSearchChain(player, session, target, queries, index + 1,
                                bestHolder[0], scoreHolder[0]));
            }

            private void playBest() {
                if (!plugin.isEnabled()) return;
                try {
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!plugin.isEnabled() || session.isStopped()) return;
                        if (bestHolder[0] != null) {
                            session.play(bestHolder[0], true);
                        } else {
                            notFound();
                        }
                    });
                } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {}
            }

            private void notFound() {
                sendMessageSafe(player, plugin.getBoomboxConfig().getMessage("prefix", null)
                        + "§cไม่พบเพลงที่ตรงกันใน SoundCloud");
                session.onFallbackFailed();
            }
        });
    }

    private void finishFallback(Player player, PlayerBoomboxSession session, AudioTrack best, double score) {
        if (!plugin.isEnabled()) return;
        try {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (!plugin.isEnabled() || session.isStopped()) return;
                if (best != null && score >= 0.35) {
                    session.play(best, true);
                } else {
                    sendMessageSafe(player, plugin.getBoomboxConfig().getMessage("prefix", null)
                            + "§cไม่พบเพลงที่ตรงกันใน SoundCloud");
                    session.onFallbackFailed();
                }
            });
        } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {}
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
        oauthTask = Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                YoutubeOauth2Handler oauth = ytSource.getOauth2Handler();
                if (oauth == null) {
                    sender.sendMessage("§cไม่พบตัวจัดการ YouTube OAuth ในระบบ");
                    return;
                }

                sender.sendMessage("§eกำลังขอรหัสยืนยันจาก Google Device Service...");
                JsonBrowser deviceCodeData = oauth.fetchDeviceCode();
                if (deviceCodeData == null || deviceCodeData.isNull()) {
                    sender.sendMessage("§cไม่สามารถดึงรหัสยืนยันจาก Google ได้ กรุณาลองใหม่อีกครั้ง");
                    return;
                }

                String userCode = deviceCodeData.get("user_code").text();
                String verificationUrl = deviceCodeData.get("verification_url").text();
                String deviceCode = deviceCodeData.get("device_code").text();
                long expiresIn = deviceCodeData.get("expires_in").asLong(300);
                long interval = Math.max(5, deviceCodeData.get("interval").asLong(5));

                sender.sendMessage("§8§m==================================================");
                sender.sendMessage(" §d§l✦ HanaBoombox - YouTube OAuth Verification ✦");
                sender.sendMessage(" §7ปลดล็อกการบล็อกบอท YouTube สำหรับโฮสติ้ง Gravelhost:");

                if (sender instanceof Player p) {
                    p.sendMessage(net.kyori.adventure.text.Component.text(" §e1. คลิกเปิดเว็บ: ")
                        .append(net.kyori.adventure.text.Component.text(verificationUrl)
                            .color(net.kyori.adventure.text.format.NamedTextColor.AQUA)
                            .decorate(net.kyori.adventure.text.format.TextDecoration.UNDERLINED)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.openUrl(verificationUrl))
                            .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(net.kyori.adventure.text.Component.text("คลิกเพื่อเปิดเว็บ")))));

                    p.sendMessage(net.kyori.adventure.text.Component.text(" §e2. กรอกรหัสนี้: ")
                        .append(net.kyori.adventure.text.Component.text(userCode)
                            .color(net.kyori.adventure.text.format.NamedTextColor.GREEN)
                            .decorate(net.kyori.adventure.text.format.TextDecoration.BOLD)
                            .clickEvent(net.kyori.adventure.text.event.ClickEvent.copyToClipboard(userCode))
                            .hoverEvent(net.kyori.adventure.text.event.HoverEvent.showText(net.kyori.adventure.text.Component.text("คลิกเพื่อคัดลอกรหัส")))));
                } else {
                    sender.sendMessage(" §e1. เปิดเว็บ: §b§n" + verificationUrl);
                    sender.sendMessage(" §e2. กรอกรหัสยืนยันนี้: §a§l" + userCode);
                }

                sender.sendMessage(" §e3. เลือกบัญชี Google แล้วกดยืนยัน (Allow)");
                sender.sendMessage(" §7(ระบบจะตรวจจับผลการยืนยันอัตโนมัติภายใน " + (expiresIn / 60) + " นาที)");
                sender.sendMessage("§8§m==================================================");

                long startTime = System.currentTimeMillis();
                long expireTime = startTime + (expiresIn * 1000L);

                while (System.currentTimeMillis() < expireTime && !shuttingDown && plugin.isEnabled()) {
                    if (!sleepWithShutdownCheck(interval * 1000L)) return;
                    try {
                        JsonBrowser tokenResponse = oauth.fetchRefreshToken(deviceCode);
                        if (tokenResponse != null && !tokenResponse.isNull()) {
                            String error = tokenResponse.get("error").text();
                            if ("authorization_pending".equals(error)) {
                                continue;
                            } else if (error != null && !error.isEmpty()) {
                                sender.sendMessage("§cการยืนยันตัวตนล้มเหลว: " + error);
                                return;
                            }

                            String refreshToken = tokenResponse.get("refresh_token").text();
                            if (refreshToken != null && !refreshToken.isEmpty()) {
                                oauth.setRefreshToken(refreshToken, false);
                                markYoutubeWorking();

                                // Save to config.yml
                                if (plugin.isEnabled()) {
                                    try {
                                        Bukkit.getScheduler().runTask(plugin, () -> {
                                            plugin.getConfig().set("youtube.oauth.enabled", true);
                                            plugin.getConfig().set("youtube.oauth.refresh-token", refreshToken);
                                            plugin.saveConfig();
                                            plugin.getBoomboxConfig().load();
                                        });
                                    } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {}
                                }

                                sender.sendMessage("§a§l✔ ยืนยันสิทธิ์สำเร็จ! ปลดล็อก YouTube ทุกเพลงเรียบร้อยแล้ว");
                                return;
                            }
                        }
                    } catch (Exception ignored) {}
                }

                sender.sendMessage("§cหมดเวลายืนยันรหัส กรุณาพิมพ์คำสั่ง /boombox oauth ใหม่อีกครั้ง");
            } catch (Exception e) {
                sender.sendMessage("§cเกิดข้อผิดพลาดในการเริ่ม OAuth: " + e.getMessage());
            }
        });
    }

    public YoutubeAudioSourceManager getYtSource() {
        return ytSource;
    }

    /**
     * สลับคำค้นหา ytsearch:/scsearch: ไปยังแหล่งที่เปิดอยู่
     * @return query ที่ปรับแล้ว หรือ null ถ้าทั้ง YouTube และ SoundCloud ถูกปิด
     */
    private String applySearchBackendToggles(String query) {
        var cfg = plugin.getBoomboxConfig();
        String lower = query.toLowerCase(Locale.ROOT);
        String text;
        if (lower.startsWith("ytsearch:")) {
            text = query.substring("ytsearch:".length());
        } else if (lower.startsWith("ytmsearch:")) {
            text = query.substring("ytmsearch:".length());
        } else if (lower.startsWith("scsearch:")) {
            text = query.substring("scsearch:".length());
            if (cfg.isSoundcloudEnabled()) return query;
            return cfg.isYoutubeEnabled() ? "ytsearch:" + text : null;
        } else {
            return query; // ลิงก์ตรง ปล่อยให้ isPlatformEnabled ตัดสิน
        }
        if (cfg.isYoutubeEnabled()) return query;
        return cfg.isSoundcloudEnabled() ? "scsearch:" + text : null;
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
                        p.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + 
                            "§cระบบเล่นเพลงถูกปิดใช้งานชั่วคราวโดยผู้ดูแลระบบ เพลงของคุณจึงถูกหยุด");
                    }
                }
            }
        }
    }

    public void shutdown() {
        shuttingDown = true;
        if (tickTask != null) {
            tickTask.cancel();
        }
        if (oauthTask != null) {
            oauthTask.cancel();
            oauthTask = null;
        }
        for (PlayerBoomboxSession session : activeSessions.values()) {
            session.destroy();
        }
        activeSessions.clear();
        playerManager.shutdown();
    }
}
