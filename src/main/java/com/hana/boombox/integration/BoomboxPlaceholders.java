package com.hana.boombox.integration;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/**
 * PlaceholderAPI: %boombox_title%, %boombox_artist%, %boombox_position%, %boombox_duration%,
 * %boombox_progress%, %boombox_playing%, %boombox_paused%, %boombox_queue%, %boombox_radius%,
 * %boombox_volume%, %boombox_loop%, %boombox_url%, %boombox_playing_total%
 */
public class BoomboxPlaceholders extends PlaceholderExpansion {

    private final HanaBoombox plugin;

    public BoomboxPlaceholders(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override public String getIdentifier() { return "boombox"; }
    @Override public String getAuthor() { return "Hana"; }
    @Override public String getVersion() { return plugin.getPluginMeta().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        String key = params.toLowerCase();
        if (key.equals("playing_total")) {
            return String.valueOf(plugin.getAudioManager().countPlaying());
        }
        if (player == null) return "";
        PlayerBoomboxSession session = plugin.getAudioManager().getSessionIfExists(player.getUniqueId());
        AudioTrack track = session != null && session.isPlaying() ? session.getAudioPlayer().getPlayingTrack() : null;

        return switch (key) {
            case "playing" -> String.valueOf(track != null);
            case "paused" -> String.valueOf(session != null && session.isPaused());
            case "title" -> track != null ? track.getInfo().title : "";
            case "artist" -> track != null ? track.getInfo().author : "";
            case "url" -> track != null && track.getInfo().uri != null ? track.getInfo().uri : "";
            case "position" -> track != null ? TimeFormat.format(track.getPosition()) : "";
            case "duration" -> track != null ? TimeFormat.format(track.getDuration()) : "";
            case "progress" -> track != null ? TimeFormat.bar(track.getPosition(), track.getDuration(), 10) : "";
            case "queue" -> session != null ? String.valueOf(session.getTrackQueue().getQueue().size()) : "0";
            case "radius" -> PlayerBoomboxSession.formatRadius(session != null
                    ? session.getCurrentRadius() : plugin.getAudioManager().getPlayerRadius(player.getUniqueId()));
            case "volume" -> String.valueOf(Math.round((session != null ? session.getTargetVolume()
                    : (float) plugin.getBoomboxConfig().getDefaultVolume()) * 100));
            case "loop" -> session != null ? session.getTrackQueue().getLoopMode().name().toLowerCase() : "off";
            default -> null;
        };
    }
}
