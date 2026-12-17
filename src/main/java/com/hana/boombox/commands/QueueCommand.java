package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class QueueCommand implements CommandExecutor {

    private final HanaBoombox plugin;

    public QueueCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.queue")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session == null) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("error-no-playing", null));
            return true;
        }

        AudioTrack current = session.getAudioPlayer().getPlayingTrack();
        List<AudioTrack> queue = session.getTrackQueue().getQueue();

        if (current == null && queue.isEmpty()) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("error-no-playing", null));
            return true;
        }

        player.sendMessage("§8======= [§d§l Playlist ของคุณ §8] =======");
        if (current != null) {
            player.sendMessage("§aกำลังเล่น: §f" + current.getInfo().title + " §7[" + formatDuration(current.getDuration()) + "]");
        } else {
            player.sendMessage("§7กำลังเล่น: (ไม่มีเพลงกำลังเล่น)");
        }
        player.sendMessage("§bโหมดวนซ้ำ: §f" + session.getTrackQueue().getLoopMode().getDisplayName());

        if (queue.isEmpty()) {
            player.sendMessage("§7(ไม่มีเพลงรออยู่ในคิว)");
        } else {
            player.sendMessage("§eเพลงถัดไป (" + queue.size() + " เพลง):");
            int count = Math.min(queue.size(), 5);
            for (int i = 0; i < count; i++) {
                AudioTrack track = queue.get(i);
                player.sendMessage(" §7" + (i + 1) + ". §f" + track.getInfo().title + " §7[" + formatDuration(track.getDuration()) + "]");
            }
            if (queue.size() > 5) {
                player.sendMessage(" §7...และอีก " + (queue.size() - 5) + " เพลง");
            }
        }
        player.sendMessage("§8==========================================");
        return true;
    }

    private String formatDuration(long millis) {
        long seconds = (millis / 1000) % 60;
        long minutes = (millis / (1000 * 60)) % 60;
        long hours = (millis / (1000 * 60 * 60));
        if (hours > 0) {
            return String.format("%02d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format("%02d:%02d", minutes, seconds);
    }
}
