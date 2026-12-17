package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PauseCommand implements CommandExecutor {

    private final HanaBoombox plugin;

    public PauseCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.pause")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session == null || session.getAudioPlayer().getPlayingTrack() == null) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("error-no-playing", null));
            return true;
        }

        session.togglePause();
        return true;
    }
}
