package com.hana.boombox.config;

import com.hana.boombox.HanaBoombox;
import org.bukkit.ChatColor;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.Map;

public class BoomboxConfig {

    private final HanaBoombox plugin;
    private boolean boomboxEnabled = true;
    private double minRadius;
    private double defaultRadius;
    private double maxRadius;
    private double defaultVolume;
    private boolean audioDucking;
    private double duckingVolume;
    private int maxQueueSize;

    private boolean preventAccidentalServerStop;

    private boolean nametagEnabled;
    private String nametagFormat;
    private int nametagMaxTitleLength;
    private double nametagHeightOffset;

    private boolean youtubeEnabled;
    private boolean soundcloudEnabled;
    private boolean spotifyEnabled;
    private boolean appleMusicEnabled;
    private boolean bandcampEnabled;
    private boolean deezerEnabled;
    private boolean bilibiliEnabled;
    private boolean niconicoEnabled;

    private boolean youtubeOauthEnabled;
    private String youtubeOauthRefreshToken;
    private boolean youtubeAutoFallback;
    private String youtubePoToken;
    private boolean youtubeOauthAutoPrompt;
    private String youtubeVisitorData;
    private String youtubeRemoteCipherUrl;
    private String youtubeRemoteCipherPassword;
    private String youtubeProxy;
    private boolean directUrlEnabled;

    private final Map<String, String> messages = new HashMap<>();

    public BoomboxConfig(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    public void load() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

        this.boomboxEnabled = config.getBoolean("audio.enabled", true);
        this.minRadius = config.getDouble("audio.min-radius", 0.0);
        this.maxRadius = config.getDouble("audio.max-radius", 100.0);
        this.defaultRadius = config.getDouble("audio.default-radius", 10.0);
        if (this.maxRadius < this.minRadius) {
            this.maxRadius = this.minRadius;
        }
        if (this.defaultRadius < this.minRadius) {
            this.defaultRadius = this.minRadius;
        }
        if (this.defaultRadius > this.maxRadius) {
            this.defaultRadius = this.maxRadius;
        }

        this.defaultVolume = config.getDouble("audio.default-volume", 0.7);
        this.audioDucking = config.getBoolean("audio.audio-ducking", false);
        this.duckingVolume = config.getDouble("audio.ducking-volume", 0.3);
        this.maxQueueSize = config.getInt("audio.max-queue-size", 50);

        this.preventAccidentalServerStop = config.getBoolean("safety.prevent-accidental-server-stop", true);

        this.nametagEnabled = config.getBoolean("nametag.enabled", true);
        this.nametagFormat = colorize(config.getString("nametag.format", "&d🎵 &f{title}"));
        this.nametagMaxTitleLength = config.getInt("nametag.max-title-length", 35);
        this.nametagHeightOffset = config.getDouble("nametag.height-offset", 0.5);

        this.youtubeEnabled = config.getBoolean("sources.youtube", true);
        this.soundcloudEnabled = config.getBoolean("sources.soundcloud", true);
        this.spotifyEnabled = config.getBoolean("sources.spotify", true);
        this.appleMusicEnabled = config.getBoolean("sources.applemusic", true);
        this.bandcampEnabled = config.getBoolean("sources.bandcamp", true);
        this.deezerEnabled = config.getBoolean("sources.deezer", true);
        this.bilibiliEnabled = config.getBoolean("sources.bilibili", true);
        this.niconicoEnabled = config.getBoolean("sources.niconico", true);

        this.youtubeOauthEnabled = config.getBoolean("youtube.oauth.enabled", false);
        this.youtubeOauthRefreshToken = config.getString("youtube.oauth.refresh-token", "");
        this.youtubeAutoFallback = config.getBoolean("youtube.auto-fallback", true);
        this.youtubeOauthAutoPrompt = config.getBoolean("youtube.oauth.auto-prompt", true);
        this.youtubePoToken = config.getString("youtube.po-token", "").trim();
        this.youtubeVisitorData = config.getString("youtube.visitor-data", "").trim();
        this.youtubeRemoteCipherUrl = config.getString("youtube.remote-cipher.url", "").trim();
        this.youtubeRemoteCipherPassword = config.getString("youtube.remote-cipher.password", "").trim();
        this.youtubeProxy = config.getString("youtube.proxy", "").trim();
        this.directUrlEnabled = config.getBoolean("sources.direct-url", false);

        messages.clear();
        if (config.isConfigurationSection("messages")) {
            for (String key : config.getConfigurationSection("messages").getKeys(false)) {
                if (config.isString("messages." + key)) {
                    messages.put(key, colorize(config.getString("messages." + key)));
                }
            }
        }
    }

    public String getMessage(String key, Map<String, String> placeholders) {
        if ("prefix".equalsIgnoreCase(key)) {
            return messages.getOrDefault("prefix", "§8[§dBoombox§8] §r");
        }
        // ค่าเริ่มต้นสำหรับข้อความที่เพิ่มใหม่ใน version นี้ (เผื่อ config.yml เดิมยังไม่มี key)
        String defaultMessage = "youtube-fallback".equalsIgnoreCase(key)
                ? "§7โหลดไม่ได้ → หาแหล่งอื่นแทน"
                : key;
        String msg = messages.getOrDefault(key, defaultMessage);
        String prefix = messages.getOrDefault("prefix", "§8[§dBoombox§8] §r");

        if (placeholders != null) {
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                msg = msg.replace("{" + entry.getKey() + "}", entry.getValue());
            }
        }
        return prefix + msg;
    }

    public String getPrefix() {
        return messages.getOrDefault("prefix", "§8[§dBoombox§8] §r");
    }

    public String getRawMessage(String path) {
        return colorize(plugin.getConfig().getString(path, path));
    }

    private String colorize(String text) {
        if (text == null) return "";
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public boolean isBoomboxEnabled() {
        return boomboxEnabled;
    }

    public void setBoomboxEnabled(boolean enabled) {
        this.boomboxEnabled = enabled;
        plugin.getConfig().set("audio.enabled", enabled);
        plugin.saveConfig();
    }

    public double getMinRadius() {
        return minRadius;
    }

    public double getDefaultRadius() {
        return defaultRadius;
    }

    public double getMaxRadius() {
        return maxRadius;
    }

    public double getDefaultVolume() {
        return defaultVolume;
    }

    public boolean isAudioDucking() {
        return audioDucking;
    }

    public double getDuckingVolume() {
        return duckingVolume;
    }

    public int getMaxQueueSize() {
        return maxQueueSize;
    }

    public boolean isPreventAccidentalServerStop() {
        return preventAccidentalServerStop;
    }

    public boolean isNametagEnabled() {
        return nametagEnabled;
    }

    public String getNametagFormat() {
        return nametagFormat;
    }

    public int getNametagMaxTitleLength() {
        return nametagMaxTitleLength;
    }

    public double getNametagHeightOffset() {
        return nametagHeightOffset;
    }

    public boolean isYoutubeEnabled() {
        return youtubeEnabled;
    }

    public boolean isSoundcloudEnabled() {
        return soundcloudEnabled;
    }

    public boolean isSpotifyEnabled() {
        return spotifyEnabled;
    }

    public boolean isAppleMusicEnabled() {
        return appleMusicEnabled;
    }

    public boolean isBandcampEnabled() {
        return bandcampEnabled;
    }

    public boolean isDeezerEnabled() {
        return deezerEnabled;
    }

    public boolean isBilibiliEnabled() {
        return bilibiliEnabled;
    }

    public boolean isNiconicoEnabled() {
        return niconicoEnabled;
    }

    public boolean isYoutubeAutoFallback() {
        return youtubeAutoFallback;
    }

    public boolean isYoutubeOauthEnabled() {
        return youtubeOauthEnabled;
    }

    public String getYoutubeOauthRefreshToken() {
        return youtubeOauthRefreshToken;
    }

    public String getYoutubePoToken() {
        return youtubePoToken == null ? "" : youtubePoToken;
    }

    public String getYoutubeVisitorData() {
        return youtubeVisitorData == null ? "" : youtubeVisitorData;
    }

    public String getYoutubeRemoteCipherUrl() {
        return youtubeRemoteCipherUrl == null ? "" : youtubeRemoteCipherUrl;
    }

    public String getYoutubeRemoteCipherPassword() {
        return youtubeRemoteCipherPassword == null ? "" : youtubeRemoteCipherPassword;
    }

    public String getYoutubeProxy() {
        return youtubeProxy == null ? "" : youtubeProxy;
    }

    /** อนุญาตให้เล่นไฟล์เสียงจากลิงก์ตรง (http/https) ทั่วไป ค่าเริ่มต้นปิด */
    public boolean isDirectUrlEnabled() {
        return directUrlEnabled;
    }

    /** แจ้งแอดมินพร้อมปุ่มคลิกเมื่อ YouTube บล็อก IP และยังไม่ได้ทำ OAuth */
    public boolean isYoutubeOauthAutoPrompt() {
        return youtubeOauthAutoPrompt;
    }
}
