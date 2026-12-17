package com.hana.boombox.audio;

import com.hana.boombox.HanaBoombox;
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
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public class PlayerBoomboxSession extends AudioEventAdapter {

    private final HanaBoombox plugin;
    private final UUID playerUuid;
    private final AudioPlayer audioPlayer;
    private final TrackQueue trackQueue;

    private EntityAudioChannel entityAudioChannel;
    private de.maxhenkel.voicechat.api.audiochannel.AudioPlayer voicechatAudioPlayer;
    private OpusEncoder opusEncoder;
    private TextDisplay nametagDisplay;

    private float currentRadius;
    private float targetVolume;
    private int currentAudioVolume;
    private volatile boolean paused = false;
    private volatile boolean stopped = true;
    /** จำนวนครั้งที่พยายามต่อสตรีมเพลงปัจจุบันที่หลุดกลางคัน (รีเซ็ตเมื่อเริ่มเพลงใหม่) */
    private int resumeAttempts = 0;
    private static final int MAX_RESUME_ATTEMPTS = 2;
    /** จำนวนเพลงที่เล่นไม่ได้ติดกัน (รีเซ็ตเมื่อมีเสียงออกจริง) กันวนข้ามเพลงไม่รู้จบ */
    private volatile int consecutiveFailures = 0;
    private static final int MAX_CONSECUTIVE_FAILURES = 5;
    private long lastSpokeTime = 0;
    private volatile boolean isCurrentTrackFallback = false;
    private final java.util.concurrent.atomic.AtomicBoolean handlingFallback = new java.util.concurrent.atomic.AtomicBoolean(false);
    private final java.util.concurrent.atomic.AtomicLong currentRequestId = new java.util.concurrent.atomic.AtomicLong(0);
    private final java.util.concurrent.atomic.AtomicLong stoppedAtRequestId = new java.util.concurrent.atomic.AtomicLong(-1);

    public PlayerBoomboxSession(HanaBoombox plugin, UUID playerUuid, AudioPlayer audioPlayer) {
        this.plugin = plugin;
        this.playerUuid = playerUuid;
        this.audioPlayer = audioPlayer;
        this.trackQueue = new TrackQueue();
        this.currentRadius = plugin.getAudioManager().getPlayerRadius(playerUuid);
        this.targetVolume = (float) plugin.getBoomboxConfig().getDefaultVolume();
        this.currentAudioVolume = (int) (this.targetVolume * 100);

        this.audioPlayer.addListener(this);
        this.audioPlayer.setFrameBufferDuration(3000);
        this.audioPlayer.setVolume(this.currentAudioVolume);
    }

    public void tick(VoicechatServerApi api) {
        Player player = Bukkit.getPlayer(playerUuid);
        if (player == null || !player.isOnline()) {
            return;
        }

        // Initialize voice channel if needed
        if (entityAudioChannel == null) {
            initVoiceChannel(api);
        }

        // Update floating nametag title position above player's head
        if (nametagDisplay != null && nametagDisplay.isValid()) {
            if (!nametagDisplay.getWorld().equals(player.getWorld())) {
                nametagDisplay.remove();
                nametagDisplay = null;
                if (audioPlayer.getPlayingTrack() != null) {
                    updateNametag(audioPlayer.getPlayingTrack().getInfo().title);
                }
            } else {
                updateDisplayPosition(player.getLocation());
            }
        }

        // Handle Audio Ducking when player speaks (smooth fading to avoid volume fluctuating)
        if (plugin.getBoomboxConfig().isAudioDucking()) {
            long now = System.currentTimeMillis();
            boolean isDucking = (now - lastSpokeTime < 1500);
            int targetVol = isDucking ? (int) (plugin.getBoomboxConfig().getDuckingVolume() * 100)
                                      : (int) (targetVolume * 100);

            if (currentAudioVolume != targetVol) {
                int step = 5; // Smooth 5% fade per tick
                if (currentAudioVolume < targetVol) {
                    currentAudioVolume = Math.min(targetVol, currentAudioVolume + step);
                } else {
                    currentAudioVolume = Math.max(targetVol, currentAudioVolume - step);
                }
                audioPlayer.setVolume(currentAudioVolume);
            }
        } else {
            int normalVol = (int) (targetVolume * 100);
            if (audioPlayer.getVolume() != normalVol) {
                currentAudioVolume = normalVol;
                audioPlayer.setVolume(normalVol);
            }
        }
    }

    public void initVoiceChannel(VoicechatServerApi api) {
        Player player = Bukkit.getPlayer(playerUuid);
        if (player == null || !player.isOnline()) return;

        Entity entity = api.fromEntity(player);
        if (entity == null) return;

        try {
            if (entityAudioChannel == null) {
                entityAudioChannel = api.createEntityAudioChannel(UUID.randomUUID(), entity);
                if (entityAudioChannel != null) {
                    float maxCap = (float) plugin.getBoomboxConfig().getMaxRadius();
                    if (currentRadius <= 0.0f) {
                        entityAudioChannel.setFilter(sp -> sp.getUuid().equals(playerUuid));
                        entityAudioChannel.setDistance(1.0f);
                    } else {
                        entityAudioChannel.setFilter(null);
                        entityAudioChannel.setDistance(Math.min(currentRadius, maxCap));
                    }
                }
            }

            // Create AudioPlayer with robust supplier that does NOT close on buffering
            if (entityAudioChannel != null) {
                if (voicechatAudioPlayer != null && voicechatAudioPlayer.isPlaying()) {
                    return;
                }

                // player เก่าที่ไม่ได้เล่นอยู่ (ยังไม่เริ่ม หรือหยุดไปแล้ว) → ทิ้งพร้อมปิด encoder ของมันเอง
                // encoder แต่ละตัวเป็นของ player ตัวเดียวเท่านั้น ห้ามส่งต่อให้ player ตัวใหม่
                if (voicechatAudioPlayer != null) {
                    try {
                        voicechatAudioPlayer.stopPlaying();
                    } catch (Exception ignored) {}
                    voicechatAudioPlayer = null;
                }
                closeEncoderQuietly(opusEncoder);
                opusEncoder = api.createEncoder();

                Supplier<short[]> pcmSupplier = new Supplier<short[]>() {
                    private long idleStartTime = 0;

                    @Override
                    public short[] get() {
                        if (stopped) {
                            return null;
                        }

                        // While paused, send silence
                        if (paused) {
                            idleStartTime = 0;
                            return new short[960];
                        }

                        // If no track is currently playing, provide a 3-second grace window for seamless track transitions
                        if (audioPlayer.getPlayingTrack() == null) {
                            if (idleStartTime == 0) {
                                idleStartTime = System.currentTimeMillis();
                            } else if (System.currentTimeMillis() - idleStartTime > 3000L) {
                                if (trackQueue.isEmpty()) {
                                    return null;
                                }
                            }
                            return new short[960];
                        }

                        idleStartTime = 0;
                        AudioFrame frame = null;
                        try {
                            // Wait up to 20ms to prevent premature null / silence gaps
                            frame = audioPlayer.provide(20, TimeUnit.MILLISECONDS);
                        } catch (Exception ignored) {}

                        if (frame == null) {
                            return new short[960]; // Buffering: send 20ms silence
                        }

                        consecutiveFailures = 0;
                        byte[] data = frame.getData();
                        if (data == null || data.length < 4) {
                            return new short[960];
                        }

                        // Convert Stereo 16-bit PCM Big-Endian to Mono 960 samples for 3D positional audio
                        int numSamples = Math.min(960, data.length / 4);
                        short[] mono = new short[960];
                        ByteBuffer buffer = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN);

                        for (int i = 0; i < numSamples; i++) {
                            short left = buffer.getShort();
                            short right = buffer.getShort();
                            mono[i] = (short) ((left + right) / 2);
                        }
                        return mono;
                    }
                };

                final OpusEncoder encoderForPlayer = opusEncoder;
                final de.maxhenkel.voicechat.api.audiochannel.AudioPlayer createdPlayer =
                        api.createAudioPlayer(entityAudioChannel, encoderForPlayer, pcmSupplier);
                voicechatAudioPlayer = createdPlayer;
                createdPlayer.setOnStopped(() -> {
                    // ปิด encoder ของ player ตัวนี้เสมอ (เดิมแค่ตั้งเป็น null ทำให้ native encoder รั่ว)
                    closeEncoderQuietly(encoderForPlayer);
                    // ล้างฟิลด์เฉพาะเมื่อยังชี้ไปที่ตัวเดิม ไม่ไปทับ player/encoder ตัวใหม่ที่สร้างหลังจากนี้
                    if (opusEncoder == encoderForPlayer) {
                        opusEncoder = null;
                    }
                    if (voicechatAudioPlayer == createdPlayer) {
                        voicechatAudioPlayer = null;
                    }
                });
            }
        } catch (Exception e) {
            plugin.getLogger().warning("Failed to initialize voice channel for " + player.getName() + ": " + e.getMessage());
        }
    }

    private static void closeEncoderQuietly(OpusEncoder encoder) {
        if (encoder == null) return;
        try {
            if (!encoder.isClosed()) {
                encoder.close();
            }
        } catch (Exception ignored) {}
    }

    private void runMainSafe(Runnable task) {
        if (!plugin.isEnabled() || task == null) return;
        if (Bukkit.isPrimaryThread()) {
            task.run();
            return;
        }
        try {
            Bukkit.getScheduler().runTask(plugin, task);
        } catch (org.bukkit.plugin.IllegalPluginAccessException ignored) {}
    }

    public void updateNametag(String rawTitle) {
        if (!plugin.getBoomboxConfig().isNametagEnabled() || !plugin.isEnabled()) return;

        Runnable task = () -> {
            if (!plugin.isEnabled()) return;
            Player player = Bukkit.getPlayer(playerUuid);
            if (player == null || !player.isOnline()) {
                removeNametag();
                return;
            }

            int maxLength = plugin.getBoomboxConfig().getNametagMaxTitleLength();
            String title = rawTitle != null ? rawTitle : "";
            if (title.length() > maxLength) {
                title = title.substring(0, Math.max(0, maxLength - 3)) + "...";
            }

            String rawText = plugin.getBoomboxConfig().getNametagFormat().replace("{title}", title);
            final String text = (currentRadius <= 0.0f) ? "§7[🔒] " + rawText : rawText;
            double baseHeight = player.isSneaking() ? 2.0 : 2.3;
            double height = baseHeight + plugin.getBoomboxConfig().getNametagHeightOffset();
            Location spawnLoc = player.getLocation().add(0, height, 0);

            if (nametagDisplay == null || !nametagDisplay.isValid()) {
                nametagDisplay = player.getWorld().spawn(spawnLoc, TextDisplay.class, display -> {
                    display.setText(text);
                    display.setBillboard(Display.Billboard.CENTER);
                    display.setDefaultBackground(false);
                    display.setBackgroundColor(org.bukkit.Color.fromARGB(120, 0, 0, 0));
                    display.setShadowed(true);
                    display.setPersistent(false);
                    display.setTeleportDuration(1);
                    display.setInterpolationDuration(0);
                    display.addScoreboardTag("hanaboombox_nametag");
                });
            } else {
                nametagDisplay.setText(text);
                nametagDisplay.teleport(spawnLoc);
            }
        };

        runMainSafe(task);
    }

    public void updateDisplayPosition(Location playerLoc) {
        if (nametagDisplay == null || !nametagDisplay.isValid()) return;
        Player player = Bukkit.getPlayer(playerUuid);
        if (player == null || !player.isOnline()) return;

        double baseHeight = player.isSneaking() ? 2.0 : 2.3;
        double height = baseHeight + plugin.getBoomboxConfig().getNametagHeightOffset();
        Location target = playerLoc.clone().add(0, height, 0);
        nametagDisplay.teleport(target);
    }

    public void removeNametag() {
        if (nametagDisplay != null) {
            TextDisplay display = nametagDisplay;
            nametagDisplay = null;
            runMainSafe(() -> {
                if (display.isValid()) {
                    display.remove();
                }
            });
        }
    }

    public void play(AudioTrack track) {
        play(track, false);
    }

    public void prepareForPlayback() {
        this.stopped = false;
        this.paused = false;
    }

    public synchronized void play(AudioTrack track, boolean isFallback) {
        // YouTube บล็อกเซิร์ฟเวอร์อยู่ → เล่นเพลงเดียวกันจาก SoundCloud ทันที (ไม่ต้องรอ YouTube ล้มเหลวก่อน)
        if (!isFallback && AudioManager.isYoutubeTrack(track) && plugin.getAudioManager().isYoutubeBlocked()) {
            trackQueue.setCurrentTrack(track);
            if (plugin.getAudioManager().playYoutubeTrackFromFallback(this, track)) {
                return;
            }
        }
        playInternal(track, isFallback, false);
    }

    /** ต่อสตรีมเพลงเดิมจากตำแหน่งที่หลุด โดยไม่รีเซ็ตตัวนับการลองใหม่ */
    private synchronized void resume(AudioTrack track, long position) {
        resumeAttempts++;
        AudioTrack resumeTrack = track.makeClone();
        if (resumeTrack.isSeekable() && position > 0) {
            resumeTrack.setPosition(position);
        }
        playInternal(resumeTrack, true, true);
    }

    /** ต่อสตรีมได้เฉพาะเมื่อหลุดกลางเพลงจริง (ไม่ใช่โหลดไม่ขึ้นตั้งแต่ต้น) และยังไม่เกินจำนวนครั้งที่กำหนด */
    private boolean canResume(AudioTrack track) {
        if (track == null || stopped) return false;
        long pos = track.getPosition();
        long dur = track.getDuration();
        return resumeAttempts < MAX_RESUME_ATTEMPTS
                && dur > 15000L && pos > 1000L && pos < (dur - 5000L);
    }

    private synchronized void playInternal(AudioTrack track, boolean isFallback, boolean isResume) {
        if (!isResume) {
            this.resumeAttempts = 0;
        }
        this.stopped = false;
        this.paused = false;
        this.isCurrentTrackFallback = isFallback;
        this.handlingFallback.set(false);

        trackQueue.setCurrentTrack(track);
        audioPlayer.playTrack(track);

        // Spawn/update floating nametag title above player
        updateNametag(track.getInfo().title);

        if (plugin.getVoiceChatIntegration().isAvailable()) {
            initVoiceChannel(plugin.getVoiceChatIntegration().getServerApi());
            if (voicechatAudioPlayer != null && !voicechatAudioPlayer.isPlaying()) {
                voicechatAudioPlayer.startPlaying();
            }
        }

        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null && player.isOnline()) {
            String radiusDisplay = (currentRadius <= 0.0f) ? "ส่วนตัว (Private)" : ((int) currentRadius + " บล็อก");
            player.sendMessage(plugin.getBoomboxConfig().getMessage("playing", java.util.Map.of(
                "title", track.getInfo().title,
                "radius", radiusDisplay
            )));
        }

        plugin.getLogger().info("[Boombox] Playing track for " + (player != null ? player.getName() : playerUuid) + ": " + track.getInfo().title);
    }

    public void queue(AudioTrack track) {
        int maxSize = plugin.getBoomboxConfig().getMaxQueueSize();
        if (audioPlayer.getPlayingTrack() == null) {
            play(track);
        } else {
            boolean success = trackQueue.enqueue(track, maxSize);
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null && player.isOnline()) {
                if (success) {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("queued", java.util.Map.of(
                        "title", track.getInfo().title,
                        "position", String.valueOf(trackQueue.getQueue().size())
                    )));
                } else {
                    player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cPlaylist ของคุณเต็มแล้ว (สูงสุด " + maxSize + " เพลง)");
                }
            }
        }
    }

    public void togglePause() {
        if (audioPlayer.getPlayingTrack() == null) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("error-no-playing", null));
            }
            return;
        }

        this.paused = !this.paused;
        audioPlayer.setPaused(this.paused);

        Player player = Bukkit.getPlayer(playerUuid);
        if (player != null) {
            if (this.paused) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("paused", null));
                if (nametagDisplay != null && nametagDisplay.isValid()) {
                    nametagDisplay.setText("§7⏸ " + nametagDisplay.getText());
                }
            } else {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("resumed", null));
                if (audioPlayer.getPlayingTrack() != null) {
                    updateNametag(audioPlayer.getPlayingTrack().getInfo().title);
                }
            }
        }
    }

    public void skip() {
        // ใช้ skipTrack() ซึ่งข้ามไปเพลงถัดไปจริงแม้เปิดโหมดวนเพลงเดียว
        AudioTrack next = trackQueue.skipTrack();
        if (next != null) {
            play(next);
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("skipped", java.util.Map.of(
                    "title", next.getInfo().title
                )));
            }
        } else {
            stop(false);
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("empty-queue", null));
            }
        }
    }

    /** ข้ามเพลงที่เล่นไม่ได้ แต่ถ้าล้มเหลวติดกันหลายเพลงให้หยุด (เช่น วนทั้งคิวแต่ไม่มีเพลงไหนเล่นได้) */
    private void skipAfterFailure() {
        if (++consecutiveFailures >= MAX_CONSECUTIVE_FAILURES) {
            consecutiveFailures = 0;
            stop(false);
            Player p = Bukkit.getPlayer(playerUuid);
            if (p != null && p.isOnline()) {
                p.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null)
                        + "§cเล่นไม่ได้ติดกัน " + MAX_CONSECUTIVE_FAILURES + " เพลง จึงหยุดเล่นไว้ก่อน ลองเปิดเพลงใหม่อีกครั้ง");
            }
            return;
        }
        skip();
    }

    public void stop() {
        stop(true);
    }

    public synchronized void stop(boolean notifyPlayer) {
        this.stopped = true;
        this.paused = false;
        this.stoppedAtRequestId.set(currentRequestId.get()); // Discard prior in-flight loads
        this.handlingFallback.set(false);
        this.isCurrentTrackFallback = false;

        audioPlayer.stopTrack();
        trackQueue.markCurrentTrackFailed();
        trackQueue.clear();
        removeNametag();

        // ปลด player + encoder ออกจาก session ทันที เพื่อให้เพลงถัดไปได้ encoder ตัวใหม่เสมอ
        // - ถ้า player กำลังเล่น: onStopped ของมันจะปิด encoder เอง (อาจเกิดทีหลังบนเธรดของ SVC)
        // - ถ้า player ไม่ได้เล่น: onStopped อาจไม่ถูกเรียก จึงปิด encoder ที่นี่เลย
        var oldPlayer = voicechatAudioPlayer;
        OpusEncoder oldEncoder = opusEncoder;
        voicechatAudioPlayer = null;
        opusEncoder = null;
        if (oldPlayer != null) {
            boolean wasPlaying = false;
            try {
                wasPlaying = oldPlayer.isPlaying();
                oldPlayer.stopPlaying();
            } catch (Exception ignored) {}
            if (!wasPlaying) {
                closeEncoderQuietly(oldEncoder);
            }
        } else {
            closeEncoderQuietly(oldEncoder);
        }

        if (notifyPlayer) {
            Player player = Bukkit.getPlayer(playerUuid);
            if (player != null && player.isOnline()) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("stopped", null));
            }
        }
    }

    public void destroy() {
        stop(false); // stop() ปลดและปิด encoder ให้แล้ว
        entityAudioChannel = null;
        try {
            audioPlayer.destroy();
        } catch (Exception ignored) {}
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

    public boolean isStopped() {
        return stopped;
    }

    public void onFallbackFailed() {
        // ถูกเรียกจากเธรดของ Lavaplayer ได้ → ทำงานบน main thread
        runMainSafe(() -> {
            this.isCurrentTrackFallback = false;
            this.handlingFallback.set(false);
            trackQueue.markCurrentTrackFailed();
            if (!this.stopped) {
                skipAfterFailure();
            }
        });
    }

    public void notifySpeaking() {
        this.lastSpokeTime = System.currentTimeMillis();
    }

    /** ข้อผิดพลาดล่าสุดจาก onTrackException ใช้แสดงผลตอน onTrackEnd(LOAD_FAILED) */
    private volatile FriendlyException lastTrackException;

    @Override
    public void onTrackEnd(AudioPlayer player, AudioTrack track, AudioTrackEndReason endReason) {
        // Lavaplayer เรียกเมธอดนี้จากเธรดของตัวเอง → ย้ายไปทำงานบน main thread ก่อนแตะ Bukkit API
        final long pos = track != null ? track.getPosition() : 0;
        final long dur = track != null ? track.getDuration() : 0;
        final FriendlyException exception = (endReason == AudioTrackEndReason.LOAD_FAILED) ? lastTrackException : null;
        lastTrackException = null;

        if (stopped || !endReason.mayStartNext) {
            return;
        }

        plugin.getLogger().info("[Boombox] Track ended for " + playerUuid + ": "
            + (track != null ? track.getInfo().title : "null")
            + " | Reason: " + endReason + " | Position: " + pos + "ms / " + dur + "ms");

        runMainSafe(() -> handleTrackEnd(track, endReason, exception));
    }

    private synchronized void handleTrackEnd(AudioTrack track, AudioTrackEndReason endReason, FriendlyException exception) {
        // ระหว่างรอคิว main thread ผู้เล่นอาจหยุดเพลงหรือเปิดเพลงใหม่ไปแล้ว → ไม่ต้องทำอะไรต่อ
        if (stopped || audioPlayer.getPlayingTrack() != null) {
            return;
        }

        // สตรีมหลุดกลางเพลง (จบก่อนเวลา หรือ error กลางคัน) → ลองต่อจากตำแหน่งเดิม แต่จำกัดจำนวนครั้ง
        if (canResume(track)) {
            plugin.getLogger().warning("[Boombox] Track '" + track.getInfo().title + "' cut off at "
                + (track.getPosition() / 1000) + "s / " + (track.getDuration() / 1000) + "s. Resuming (attempt "
                + (resumeAttempts + 1) + "/" + MAX_RESUME_ATTEMPTS + ")...");
            resume(track, track.getPosition());
            return;
        }

        if (endReason == AudioTrackEndReason.LOAD_FAILED) {
            this.isCurrentTrackFallback = false;
            handlingFallback.set(false);

            // เพลง YouTube เล่นไม่ได้ → หาเพลงเดียวกันจาก SoundCloud แทนการข้ามเพลง
            if (AudioManager.isYoutubeTrack(track)) {
                if (exception != null && YoutubeBlockTracker.isBlockError(exception)) {
                    plugin.getAudioManager().markYoutubeBlocked();
                }
                if (plugin.getAudioManager().playYoutubeTrackFromFallback(this, track)) {
                    return;
                }
            }

            trackQueue.markCurrentTrackFailed();
            Player p = Bukkit.getPlayer(playerUuid);
            if (p != null && p.isOnline()) {
                String reason = exception != null && exception.getMessage() != null
                        ? firstLine(exception.getMessage()) : "Unknown error";
                p.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null)
                    + "§cไม่สามารถเล่นเพลง §f" + (track != null ? track.getInfo().title : "") + " §cได้: §e" + reason);
            }
            skipAfterFailure();
            return;
        }

        AudioTrack next = trackQueue.nextTrack();
        if (next != null) {
            play(next);
        } else {
            stop(false);
            Player p = Bukkit.getPlayer(playerUuid);
            if (p != null && p.isOnline()) {
                p.sendMessage(plugin.getBoomboxConfig().getMessage("empty-queue", null));
            }
        }
    }

    @Override
    public void onTrackException(AudioPlayer player, AudioTrack track, FriendlyException exception) {
        // Lavaplayer จะเรียก onTrackEnd(LOAD_FAILED) ตามมาเสมอ → เก็บ error ไว้แล้วจัดการที่นั่นที่เดียว
        // (เดิมจัดการทั้งสองที่ ทำให้ลองโหลดซ้ำไม่รู้จบ)
        lastTrackException = exception;
        plugin.getLogger().warning("[Boombox] Audio track playback error for "
            + (track != null ? track.getInfo().title : "null") + ": " + firstLine(exception.getMessage()));
    }

    private static String firstLine(String text) {
        if (text == null) return "";
        int nl = text.indexOf('\n');
        return nl >= 0 ? text.substring(0, nl).trim() : text.trim();
    }


    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public AudioPlayer getAudioPlayer() {
        return audioPlayer;
    }

    public TrackQueue getTrackQueue() {
        return trackQueue;
    }

    public float getCurrentRadius() {
        return currentRadius;
    }

    public void setCurrentRadius(float currentRadius) {
        plugin.getAudioManager().setPlayerRadius(playerUuid, currentRadius);
    }

    public void applyRadius(float currentRadius) {
        float minRadius = (float) plugin.getBoomboxConfig().getMinRadius();
        float maxCap = (float) plugin.getBoomboxConfig().getMaxRadius();
        this.currentRadius = (currentRadius <= 0.0f && minRadius <= 0.0f) ? 0.0f : Math.min(Math.max(minRadius, currentRadius), maxCap);
        if (entityAudioChannel != null) {
            if (this.currentRadius <= 0.0f) {
                entityAudioChannel.setFilter(sp -> sp.getUuid().equals(playerUuid));
                entityAudioChannel.setDistance(1.0f);
            } else {
                entityAudioChannel.setFilter(null);
                entityAudioChannel.setDistance(this.currentRadius);
            }
        }
    }

    public float getTargetVolume() {
        return targetVolume;
    }

    public void setTargetVolume(float targetVolume) {
        this.targetVolume = Math.max(0.05f, Math.min(1.0f, targetVolume));
        this.currentAudioVolume = (int) (this.targetVolume * 100);
        this.audioPlayer.setVolume(this.currentAudioVolume);
    }

    public boolean isPlaying() {
        return !stopped && audioPlayer.getPlayingTrack() != null;
    }

    public boolean isPaused() {
        return paused;
    }

    public TextDisplay getNametagDisplay() {
        return nametagDisplay;
    }
}
