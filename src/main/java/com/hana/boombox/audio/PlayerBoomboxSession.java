package com.hana.boombox.audio;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.data.PlayerSettings;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.lyrics.LyricLine;
import com.hana.boombox.voice.VoiceChatCategory;
import com.hana.boombox.util.PermissionLimits;
import com.hana.boombox.util.Tasks;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.player.AudioPlayer;
import com.sedmelluq.discord.lavaplayer.player.event.AudioEventAdapter;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackEndReason;
import com.sedmelluq.discord.lavaplayer.track.playback.AudioFrame;
import de.maxhenkel.voicechat.api.Entity;
import de.maxhenkel.voicechat.api.VoicechatServerApi;
import de.maxhenkel.voicechat.api.audiochannel.EntityAudioChannel;
import de.maxhenkel.voicechat.api.opus.OpusEncoder;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;

/**
 * เครื่องเล่นเพลงของผู้เล่นหนึ่งคน: ดึงเสียงจาก Lavaplayer แล้วส่งเข้า Simple Voice Chat แบบเสียงติดตัว
 * งานที่แตะ Bukkit ทั้งหมดรันบนเธรดของผู้เล่นเจ้าของ (ใช้ได้ทั้ง Paper และ Folia)
 */
public class PlayerBoomboxSession extends AudioEventAdapter {

    private static final int MAX_RESUME_ATTEMPTS = 2;
    private static final int MAX_CONSECUTIVE_FAILURES = 5;

    private final HanaBoombox plugin;
    private final UUID playerUuid;
    private final AudioPlayer audioPlayer;
    private final TrackQueue trackQueue = new TrackQueue();

    // Simple Voice Chat
    private EntityAudioChannel entityAudioChannel;
    private volatile de.maxhenkel.voicechat.api.audiochannel.AudioPlayer voicechatAudioPlayer;
    private volatile OpusEncoder opusEncoder;

    // การแสดงผล
    private TextDisplay nametagDisplay;
    private BossBar bossBar;
    private boolean bossBarShown = false;
    private ScheduledTask tickTask;
    private long tickCounter = 0;
    private volatile float audioLevel = 0f;
    private volatile List<LyricLine> lyrics = List.of();
    private volatile AudioTrack lyricsTrack;
    private int lastLyricIndex = -1;

    // สถานะการเล่น
    private volatile float currentRadius;
    private volatile float targetVolume;
    private int currentAudioVolume;
    private volatile boolean paused = false;
    private volatile boolean stopped = true;
    private volatile long lastSpokeTime = 0;
    private int resumeAttempts = 0;
    private volatile int consecutiveFailures = 0;
    private volatile FriendlyException lastTrackException;
    private final AtomicLong currentRequestId = new AtomicLong(0);
    private final AtomicLong stoppedAtRequestId = new AtomicLong(-1);

    public PlayerBoomboxSession(HanaBoombox plugin, UUID playerUuid, AudioPlayer audioPlayer) {
        this.plugin = plugin;
        this.playerUuid = playerUuid;
        this.audioPlayer = audioPlayer;
        PlayerSettings settings = plugin.getSettings().get(playerUuid);
        this.currentRadius = plugin.getAudioManager().getPlayerRadius(playerUuid);
        float savedVolume = settings.getVolume() != null ? settings.getVolume() : (float) plugin.getBoomboxConfig().getDefaultVolume();
        this.targetVolume = clampVolume(savedVolume);
        this.currentAudioVolume = (int) (targetVolume * 100);

        this.audioPlayer.addListener(this);
        this.audioPlayer.setFrameBufferDuration(3000);
        this.audioPlayer.setVolume(currentAudioVolume);
    }

    // =====================================================================
    // วงจรชีวิต
    // =====================================================================

    /** เริ่มงานรายติ๊กบนเธรดของผู้เล่น (หยุดเองเมื่อผู้เล่นออก) */
    public void start(Player owner) {
        if (tickTask != null) return;
        tickTask = plugin.getTasks().entityTimer(owner, t -> tick(), 1L, 1L);
    }

    private Player owner() {
        Player p = Bukkit.getPlayer(playerUuid);
        return p != null && p.isOnline() ? p : null;
    }

    /** รันบนเธรดของผู้เล่นเจ้าของ (ถ้าผู้เล่นออฟไลน์จะไม่รัน) */
    private void onOwnerThread(Runnable task) {
        Player p = owner();
        if (p != null) plugin.getTasks().entity(p, task);
    }

    private void tick() {
        Player player = owner();
        if (player == null) return;
        tickCounter++;

        if (entityAudioChannel == null && plugin.getVoiceChatIntegration().isAvailable()) {
            initVoiceChannel(plugin.getVoiceChatIntegration().getServerApi());
        }

        followNametag(player);
        applyDucking();

        if (tickCounter % 5 == 0) updateLyrics(player);
        if (tickCounter % 4 == 0) spawnParticles(player);
        if (tickCounter % 20 == 0) {
            updateBossBar(player);
            enforceZone(player);
        }
    }

    // =====================================================================
    // Simple Voice Chat
    // =====================================================================

    public void initVoiceChannel(VoicechatServerApi api) {
        Player player = owner();
        if (player == null) return;
        Entity entity = api.fromEntity(player);
        if (entity == null) return;

        try {
            if (entityAudioChannel == null) {
                entityAudioChannel = api.createEntityAudioChannel(UUID.randomUUID(), entity);
                if (entityAudioChannel == null) return;
                entityAudioChannel.setCategory(VoiceChatCategory.ID);
                applyChannelRange();
            }

            if (voicechatAudioPlayer != null && voicechatAudioPlayer.isPlaying()) {
                return;
            }

            // encoder แต่ละตัวเป็นของ player ตัวเดียวเท่านั้น ห้ามส่งต่อให้ player ตัวใหม่
            if (voicechatAudioPlayer != null) {
                try {
                    voicechatAudioPlayer.stopPlaying();
                } catch (Exception ignored) {}
                voicechatAudioPlayer = null;
            }
            closeEncoderQuietly(opusEncoder);
            opusEncoder = api.createEncoder();

            final OpusEncoder encoderForPlayer = opusEncoder;
            final de.maxhenkel.voicechat.api.audiochannel.AudioPlayer created =
                    api.createAudioPlayer(entityAudioChannel, encoderForPlayer, pcmSupplier());
            voicechatAudioPlayer = created;
            created.setOnStopped(() -> {
                closeEncoderQuietly(encoderForPlayer);
                if (opusEncoder == encoderForPlayer) opusEncoder = null;
                if (voicechatAudioPlayer == created) voicechatAudioPlayer = null;
            });
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to initialize voice channel for " + player.getName() + ": " + e.getMessage());
        }
    }

    /** แปลงเสียงสเตอริโอ 48kHz จาก Lavaplayer เป็นโมโน 20ms สำหรับเสียง 3 มิติ */
    private Supplier<short[]> pcmSupplier() {
        return new Supplier<>() {
            private long idleStart = 0;

            @Override
            public short[] get() {
                if (stopped) return null;
                if (paused) {
                    idleStart = 0;
                    audioLevel = 0f;
                    return new short[960];
                }
                if (audioPlayer.getPlayingTrack() == null) {
                    // ช่วงรอยต่อระหว่างเพลง ให้เวลา 3 วินาทีก่อนปิดช่องเสียง
                    if (idleStart == 0) {
                        idleStart = System.currentTimeMillis();
                    } else if (System.currentTimeMillis() - idleStart > 3000L && trackQueue.isEmpty()) {
                        return null;
                    }
                    audioLevel = 0f;
                    return new short[960];
                }
                idleStart = 0;

                AudioFrame frame = null;
                try {
                    frame = audioPlayer.provide(20, TimeUnit.MILLISECONDS);
                } catch (Exception ignored) {}
                if (frame == null) return new short[960];

                byte[] data = frame.getData();
                if (data == null || data.length < 4) return new short[960];
                consecutiveFailures = 0;

                int samples = Math.min(960, data.length / 4);
                short[] mono = new short[960];
                ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);
                double sumSquares = 0;
                for (int i = 0; i < samples; i++) {
                    short left = buffer.getShort();
                    short right = buffer.getShort();
                    short m = (short) ((left + right) / 2);
                    mono[i] = m;
                    sumSquares += (double) m * m;
                }
                // ความดังเฉลี่ย (RMS) 0-1 ใช้ทำอนุภาคเต้นตามเพลง
                audioLevel = (float) Math.min(1.0, Math.sqrt(sumSquares / Math.max(1, samples)) / 12000.0);
                return mono;
            }
        };
    }

    /** ระยะเสียงและตัวกรองผู้ฟัง: โหมดส่วนตัว และผู้ฟังที่ปิดเสียงเจ้าของไว้ */
    private void applyChannelRange() {
        EntityAudioChannel channel = entityAudioChannel;
        if (channel == null) return;
        boolean isPrivate = currentRadius <= 0.0f;
        channel.setDistance(isPrivate ? 1.0f : currentRadius);
        channel.setFilter(listener -> canHear(listener.getUuid()));
    }

    /** ผู้ฟังคนนี้ควรได้ยินเพลงของเจ้าของหรือไม่ */
    public boolean canHear(UUID listener) {
        if (listener.equals(playerUuid)) return true;
        if (currentRadius <= 0.0f) return false;
        PlayerSettings settings = plugin.getSettings().peek(listener);
        return settings == null || !settings.isMuting(playerUuid);
    }

    private static void closeEncoderQuietly(OpusEncoder encoder) {
        if (encoder == null) return;
        try {
            if (!encoder.isClosed()) encoder.close();
        } catch (Exception ignored) {}
    }

    // =====================================================================
    // การเล่น
    // =====================================================================

    public void prepareForPlayback() {
        this.stopped = false;
        this.paused = false;
    }

    public void play(AudioTrack track) {
        play(track, false);
    }

    public synchronized void play(AudioTrack track, boolean isFallback) {
        // YouTube บล็อกเซิร์ฟเวอร์อยู่ → เล่นเพลงเดียวกันจากแหล่งสำรองทันที
        if (!isFallback && AudioManager.isYoutubeTrack(track) && plugin.getAudioManager().isYoutubeBlocked()) {
            trackQueue.setCurrentTrack(track);
            if (plugin.getAudioManager().playYoutubeTrackFromFallback(this, track)) {
                return;
            }
        }
        playInternal(track, false);
    }

    private synchronized void resume(AudioTrack track, long position) {
        resumeAttempts++;
        AudioTrack clone = track.makeClone();
        if (clone.isSeekable() && position > 0) clone.setPosition(position);
        playInternal(clone, true);
    }

    private boolean canResume(AudioTrack track) {
        if (track == null || stopped) return false;
        long pos = track.getPosition();
        long dur = track.getDuration();
        return resumeAttempts < MAX_RESUME_ATTEMPTS && dur > 15000L && pos > 1000L && pos < (dur - 5000L);
    }

    private synchronized void playInternal(AudioTrack track, boolean isResume) {
        if (!isResume) {
            resumeAttempts = 0;
            lyrics = List.of();
            lyricsTrack = track;
            lastLyricIndex = -1;
            plugin.getLyrics().fetch(track).thenAccept(lines -> {
                if (lyricsTrack == track) lyrics = lines;
            });
        }
        this.stopped = false;
        this.paused = false;

        trackQueue.setCurrentTrack(track);
        audioPlayer.playTrack(track);
        updateNametag(track.getInfo().title);

        if (plugin.getVoiceChatIntegration().isAvailable()) {
            onOwnerThread(() -> {
                initVoiceChannel(plugin.getVoiceChatIntegration().getServerApi());
                var vc = voicechatAudioPlayer;
                if (vc != null && !vc.isPlaying()) vc.startPlaying();
            });
        }

        if (!isResume) {
            msg("playback.now-playing", Lang.p("title", track.getInfo().title), Lang.c("radius", radiusLabel(owner())));
        }
        onOwnerThread(() -> updateBossBar(owner()));
        plugin.getLogger().info("[Boombox] Playing for " + playerUuid + ": " + track.getInfo().title);
    }

    public void queue(AudioTrack track) {
        Player player = owner();
        long maxMillis = PermissionLimits.durationMillis(player, plugin.getBoomboxConfig().getMaxTrackMinutes());
        if (maxMillis > 0 && track.getDuration() > maxMillis && track.getDuration() != Long.MAX_VALUE) {
            msg("playback.too-long", Lang.p("title", track.getInfo().title), Lang.p("max", maxMillis / 60000));
            return;
        }
        if (audioPlayer.getPlayingTrack() == null) {
            play(track);
            return;
        }
        int max = queueLimit();
        if (trackQueue.enqueue(track, max)) {
            msg("playback.queued", Lang.p("title", track.getInfo().title), Lang.p("position", trackQueue.getQueue().size()));
        } else {
            msg("playback.queue-full", Lang.p("max", max));
        }
    }

    public int queueLimit() {
        return PermissionLimits.queue(owner(), plugin.getBoomboxConfig().getMaxQueueSize());
    }

    public void togglePause() {
        if (audioPlayer.getPlayingTrack() == null) {
            msg("playback.nothing-playing");
            return;
        }
        paused = !paused;
        audioPlayer.setPaused(paused);
        msg(paused ? "playback.paused" : "playback.resumed");
        AudioTrack current = audioPlayer.getPlayingTrack();
        if (current != null) updateNametag(current.getInfo().title);
        onOwnerThread(() -> updateBossBar(owner()));
    }

    public void skip() {
        AudioTrack next = trackQueue.skipTrack();
        if (next != null) {
            play(next);
        } else {
            stop(false);
            msg("playback.queue-ended");
        }
    }

    /** @return false ถ้าเพลงนี้เลื่อนตำแหน่งไม่ได้ */
    public boolean seek(long positionMillis) {
        AudioTrack track = audioPlayer.getPlayingTrack();
        if (track == null || !track.isSeekable()) return false;
        long clamped = Math.max(0, Math.min(positionMillis, Math.max(0, track.getDuration() - 1000)));
        track.setPosition(clamped);
        lastLyricIndex = -1;
        onOwnerThread(() -> updateBossBar(owner()));
        return true;
    }

    public void stop() {
        stop(true);
    }

    public synchronized void stop(boolean notifyPlayer) {
        this.stopped = true;
        this.paused = false;
        this.stoppedAtRequestId.set(currentRequestId.get());
        this.lyrics = List.of();
        this.lyricsTrack = null;
        this.audioLevel = 0f;

        audioPlayer.stopTrack();
        trackQueue.markCurrentTrackFailed();
        trackQueue.clear();
        removeNametag();
        onOwnerThread(this::hideBossBar);

        // ปลด player + encoder ทันที เพื่อให้เพลงถัดไปได้ encoder ตัวใหม่เสมอ
        var oldPlayer = voicechatAudioPlayer;
        OpusEncoder oldEncoder = opusEncoder;
        voicechatAudioPlayer = null;
        opusEncoder = null;
        boolean wasPlaying = false;
        if (oldPlayer != null) {
            try {
                wasPlaying = oldPlayer.isPlaying();
                oldPlayer.stopPlaying();
            } catch (Exception ignored) {}
        }
        if (!wasPlaying) closeEncoderQuietly(oldEncoder); // ถ้ากำลังเล่น onStopped จะปิดให้เอง

        if (notifyPlayer) msg("playback.stopped");
    }

    public void destroy() {
        stop(false);
        if (tickTask != null) {
            tickTask.cancel();
            tickTask = null;
        }
        Player p = owner();
        if (p != null && bossBar != null) p.hideBossBar(bossBar);
        entityAudioChannel = null;
        try {
            audioPlayer.destroy();
        } catch (Exception ignored) {}
    }

    // =====================================================================
    // เหตุการณ์จาก Lavaplayer (เธรดของ Lavaplayer → ย้ายไปเธรดของผู้เล่น)
    // =====================================================================

    @Override
    public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason endReason) {
        final FriendlyException exception = endReason == AudioTrackEndReason.LOAD_FAILED ? lastTrackException : null;
        lastTrackException = null;
        if (stopped || !endReason.mayStartNext) return;

        plugin.getLogger().info("[Boombox] Track ended for " + playerUuid + ": "
                + (track != null ? track.getInfo().title : "null") + " | " + endReason
                + " | " + (track != null ? track.getPosition() + "/" + track.getDuration() + "ms" : ""));
        onOwnerThread(() -> handleTrackEnd(track, endReason, exception));
    }

    private synchronized void handleTrackEnd(AudioTrack track, AudioTrackEndReason endReason, FriendlyException exception) {
        if (stopped || audioPlayer.getPlayingTrack() != null) return;

        if (canResume(track)) {
            plugin.getLogger().warning("[Boombox] '" + track.getInfo().title + "' cut off at "
                    + (track.getPosition() / 1000) + "s, resuming (" + (resumeAttempts + 1) + "/" + MAX_RESUME_ATTEMPTS + ")");
            resume(track, track.getPosition());
            return;
        }

        if (endReason == AudioTrackEndReason.LOAD_FAILED) {
            if (AudioManager.isYoutubeTrack(track)) {
                if (exception != null && YoutubeBlockTracker.isBlockError(exception)) {
                    plugin.getAudioManager().markYoutubeBlocked();
                }
                if (plugin.getAudioManager().playYoutubeTrackFromFallback(this, track)) return;
            }
            trackQueue.markCurrentTrackFailed();
            String reason = exception != null && exception.getMessage() != null ? firstLine(exception.getMessage()) : "-";
            msg("playback.track-failed", Lang.p("title", track != null ? track.getInfo().title : "-"), Lang.p("reason", reason));
            skipAfterFailure();
            return;
        }

        AudioTrack next = trackQueue.nextTrack();
        if (next != null) {
            play(next);
        } else {
            stop(false);
            msg("playback.queue-ended");
        }
    }

    @Override
    public void onTrackException(AudioPlayer player, AudioTrack track, FriendlyException exception) {
        // Lavaplayer จะเรียก onTrackEnd(LOAD_FAILED) ตามมาเสมอ จัดการที่นั่นที่เดียว
        lastTrackException = exception;
        plugin.getLogger().warning("[Boombox] Playback error for "
                + (track != null ? track.getInfo().title : "null") + ": " + firstLine(exception.getMessage()));
    }

    public void onFallbackFailed() {
        onOwnerThread(() -> {
            trackQueue.markCurrentTrackFailed();
            if (!stopped) skipAfterFailure();
        });
    }

    private void skipAfterFailure() {
        if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
            consecutiveFailures = 0;
            stop(false);
            msg("playback.too-many-failures", Lang.p("count", MAX_CONSECUTIVE_FAILURES));
            return;
        }
        skip();
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        int nl = text.indexOf('\n');
        return nl >= 0 ? text.substring(0, nl).trim() : text.trim();
    }

    // =====================================================================
    // การแสดงผล: ป้ายชื่อเพลง, BossBar, เนื้อเพลง, อนุภาค
    // =====================================================================

    public void updateNametag(String rawTitle) {
        if (!plugin.getBoomboxConfig().isNametagEnabled()) return;
        onOwnerThread(() -> {
            Player player = owner();
            if (player == null) return;
            int maxLength = plugin.getBoomboxConfig().getNametagMaxTitleLength();
            String title = rawTitle != null ? rawTitle : "";
            if (title.length() > maxLength) title = title.substring(0, Math.max(0, maxLength - 3)) + "...";
            String text = plugin.getBoomboxConfig().getNametagFormat().replace("{title}", title);
            if (paused) text = "§7⏸ " + text;
            else if (currentRadius <= 0.0f) text = "§7[🔒] " + text;
            final String finalText = text;
            Location loc = nametagLocation(player, player.getLocation());

            if (nametagDisplay == null || !nametagDisplay.isValid()) {
                nametagDisplay = player.getWorld().spawn(loc, TextDisplay.class, d -> {
                    d.setText(finalText);
                    d.setBillboard(Display.Billboard.CENTER);
                    d.setDefaultBackground(false);
                    d.setBackgroundColor(org.bukkit.Color.fromARGB(120, 0, 0, 0));
                    d.setShadowed(true);
                    d.setPersistent(false);
                    d.setTeleportDuration(1);
                    d.addScoreboardTag("hanaboombox_nametag");
                });
            } else {
                nametagDisplay.setText(finalText);
                moveDisplay(nametagDisplay, loc);
            }
        });
    }

    private static void moveDisplay(TextDisplay display, Location to) {
        // Folia ไม่อนุญาต teleport แบบ sync
        if (Tasks.isFolia()) display.teleportAsync(to);
        else display.teleport(to);
    }

    private Location nametagLocation(Player player, Location base) {
        double height = (player.isSneaking() ? 2.0 : 2.3) + plugin.getBoomboxConfig().getNametagHeightOffset();
        return base.clone().add(0, height, 0);
    }

    private void followNametag(Player player) {
        TextDisplay display = nametagDisplay;
        if (display == null || !display.isValid()) return;
        if (!display.getWorld().equals(player.getWorld())) {
            display.remove();
            nametagDisplay = null;
            AudioTrack current = audioPlayer.getPlayingTrack();
            if (current != null) updateNametag(current.getInfo().title);
            return;
        }
        moveDisplay(display, nametagLocation(player, player.getLocation()));
    }

    /** ย้ายป้ายตามผู้เล่นทันที (เรียกจาก PlayerMoveEvent ซึ่งอยู่บนเธรดของผู้เล่นแล้ว) */
    public void updateDisplayPosition(Location playerLoc) {
        Player player = owner();
        TextDisplay display = nametagDisplay;
        if (player == null || display == null || !display.isValid()) return;
        if (!display.getWorld().equals(playerLoc.getWorld())) return;
        moveDisplay(display, nametagLocation(player, playerLoc));
    }

    public void removeNametag() {
        TextDisplay display = nametagDisplay;
        nametagDisplay = null;
        if (display == null) return;
        plugin.getTasks().entity(display, () -> {
            if (display.isValid()) display.remove();
        });
    }

    private void updateBossBar(Player player) {
        if (player == null) return;
        AudioTrack track = audioPlayer.getPlayingTrack();
        boolean enabled = plugin.getBoomboxConfig().isBossBarEnabled()
                && plugin.getSettings().get(playerUuid).isBossBar();
        if (!enabled || track == null || stopped) {
            hideBossBar();
            return;
        }
        long pos = track.getPosition();
        long dur = track.getDuration();
        Component name = paused
                ? plugin.getLang().get(player, "bossbar.paused", Lang.p("title", track.getInfo().title))
                : plugin.getLang().get(player, "bossbar.title", Lang.p("title", track.getInfo().title),
                        Lang.p("position", TimeFormat.format(pos)), Lang.p("duration", TimeFormat.format(dur)));
        float progress = dur <= 0 || dur == Long.MAX_VALUE ? 1f : Math.max(0f, Math.min(1f, (float) pos / dur));
        if (bossBar == null) {
            bossBar = BossBar.bossBar(name, progress, BossBar.Color.PINK, BossBar.Overlay.PROGRESS);
        } else {
            bossBar.name(name);
            bossBar.progress(progress);
        }
        if (!bossBarShown) {
            player.showBossBar(bossBar);
            bossBarShown = true;
        }
    }

    private void hideBossBar() {
        if (bossBar == null || !bossBarShown) return;
        Player p = owner();
        if (p != null) p.hideBossBar(bossBar);
        bossBarShown = false;
    }

    public void refreshBossBar() {
        onOwnerThread(() -> updateBossBar(owner()));
    }

    /** แสดงเนื้อเพลงบรรทัดปัจจุบันบน action bar ให้เจ้าของและผู้ฟังรอบตัวที่เปิดเนื้อเพลงไว้ */
    private void updateLyrics(Player owner) {
        List<LyricLine> lines = lyrics;
        AudioTrack track = audioPlayer.getPlayingTrack();
        if (lines.isEmpty() || track == null || paused || !plugin.getBoomboxConfig().isLyricsEnabled()) return;
        int index = LyricLine.indexAt(lines, track.getPosition());
        if (index < 0 || index == lastLyricIndex) return;
        lastLyricIndex = index;
        String text = lines.get(index).text();
        if (text.isBlank()) return;
        Component line = Component.text("♪ " + text, net.kyori.adventure.text.format.NamedTextColor.LIGHT_PURPLE);

        for (Player listener : nearbyListeners(owner)) {
            if (plugin.getSettings().get(listener.getUniqueId()).isLyrics()) {
                listener.sendActionBar(line);
            }
        }
    }

    /** ผู้เล่นที่ได้ยินเพลงนี้ (อยู่ในระยะ ไม่ได้ปิดเสียง) รวมเจ้าของ */
    public List<Player> nearbyListeners(Player owner) {
        if (currentRadius <= 0.0f) return List.of(owner);
        try {
            return owner.getWorld().getNearbyPlayers(owner.getLocation(), currentRadius).stream()
                    .filter(p -> canHear(p.getUniqueId()))
                    .toList();
        } catch (RuntimeException e) {
            // Folia: ผู้ฟังบางคนอยู่นอก region ของเจ้าของ
            return List.of(owner);
        }
    }

    private void spawnParticles(Player player) {
        if (!plugin.getBoomboxConfig().isParticlesEnabled() || paused || stopped || currentRadius <= 0.0f) return;
        if (audioPlayer.getPlayingTrack() == null) return;
        float level = audioLevel;
        if (level < 0.08f) return;
        int count = 1 + (int) (level * 3);
        Location base = player.getLocation().add(0, 2.0, 0);
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        for (int i = 0; i < count; i++) {
            Location at = base.clone().add(rnd.nextDouble(-0.6, 0.6), rnd.nextDouble(0, 0.5), rnd.nextDouble(-0.6, 0.6));
            // อนุภาค NOTE: offsetX คือสี (0-1), count 0 = ใช้ offset เป็นสี
            player.getWorld().spawnParticle(Particle.NOTE, at, 0, rnd.nextDouble(), 0, 0, 1);
        }
    }

    private void enforceZone(Player player) {
        if (stopped || audioPlayer.getPlayingTrack() == null) return;
        if (!plugin.getZones().canPlayAt(player, player.getLocation())) {
            stop(false);
            msg("playback.stopped-zone");
        }
    }

    // =====================================================================
    // ระดับเสียง / ระยะ / Ducking
    // =====================================================================

    private void applyDucking() {
        int desired = plugin.getBoomboxConfig().isAudioDucking() && System.currentTimeMillis() - lastSpokeTime < 1500
                ? (int) (plugin.getBoomboxConfig().getDuckingVolume() * 100)
                : (int) (targetVolume * 100);
        if (currentAudioVolume != desired) {
            currentAudioVolume = currentAudioVolume < desired
                    ? Math.min(desired, currentAudioVolume + 5)
                    : Math.max(desired, currentAudioVolume - 5);
            audioPlayer.setVolume(currentAudioVolume);
        }
    }

    public void notifySpeaking() {
        this.lastSpokeTime = System.currentTimeMillis();
    }

    public void applyRadius(float radius) {
        this.currentRadius = radius;
        applyChannelRange();
        AudioTrack current = audioPlayer.getPlayingTrack();
        if (current != null) updateNametag(current.getInfo().title);
    }

    /** ตัวกรองผู้ฟังอ่านค่าปิดเสียงแบบสด จึงเรียกเพื่อให้ช่องเสียงอ่านค่าใหม่เท่านั้น */
    public void refreshListenerFilter() {
        applyChannelRange();
    }

    public Component radiusLabel(Player viewer) {
        return currentRadius <= 0.0f
                ? plugin.getLang().get(viewer, "radius.private")
                : plugin.getLang().get(viewer, "radius.blocks", Lang.p("radius", formatRadius(currentRadius)));
    }

    public static String formatRadius(float radius) {
        return radius == (long) radius ? String.valueOf((long) radius) : String.format("%.1f", radius);
    }

    private static float clampVolume(float v) {
        return Math.max(0.01f, Math.min(1.0f, v));
    }

    public void setTargetVolume(float volume) {
        this.targetVolume = clampVolume(volume);
        this.currentAudioVolume = (int) (targetVolume * 100);
        this.audioPlayer.setVolume(currentAudioVolume);
        plugin.getSettings().get(playerUuid).setVolume(targetVolume);
        plugin.getSettings().markDirty();
    }

    // =====================================================================
    // ข้อความ / request id / getter
    // =====================================================================

    private void msg(String key, TagResolver... placeholders) {
        Player p = owner();
        if (p != null) plugin.getLang().send(p, key, placeholders);
    }

    public long nextRequestId() {
        return currentRequestId.incrementAndGet();
    }

    public long getCurrentRequestId() {
        return currentRequestId.get();
    }

    public boolean isRequestCancelled(long requestId) {
        return requestId <= stoppedAtRequestId.get();
    }

    public boolean isStopped() { return stopped; }
    public boolean isPaused() { return paused; }
    public boolean isPlaying() { return !stopped && audioPlayer.getPlayingTrack() != null; }
    public UUID getPlayerUuid() { return playerUuid; }
    public AudioPlayer getAudioPlayer() { return audioPlayer; }
    public TrackQueue getTrackQueue() { return trackQueue; }
    public float getCurrentRadius() { return currentRadius; }
    public float getTargetVolume() { return targetVolume; }
    public float getAudioLevel() { return audioLevel; }
    public TextDisplay getNametagDisplay() { return nametagDisplay; }
}
