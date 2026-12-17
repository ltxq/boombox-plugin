package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

public class PlayCommand implements CommandExecutor, TabCompleter {

    private final HanaBoombox plugin;

    public PlayCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.play")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        if (!plugin.getBoomboxConfig().isBoomboxEnabled() && !player.isOp() && !player.hasPermission("hanaboombox.admin")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cระบบเล่นเพลง Boombox ถูกปิดใช้งานชั่วคราวโดยผู้ดูแลระบบ");
            return true;
        }

        if (args.length == 0) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cการใช้งาน: §f/play <url>");
            return true;
        }

        String url = String.join(" ", args);
        player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§7กำลังค้นหาและโหลดเพลง... §f" + (url.length() > 50 ? url.substring(0, 47) + "..." : url));
        plugin.getLogger().info("[Boombox] Player " + player.getName() + " executed /play: " + url);
        plugin.getAudioManager().loadAndPlay(player, url);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of(
                "https://www.youtube.com/watch?v=",
                "https://soundcloud.com/",
                "https://music.apple.com/",
                "https://bandcamp.com/",
                "https://www.deezer.com/track/",
                "https://www.bilibili.com/video/",
                "https://www.nicovideo.jp/watch/"
            );
        }
        return Collections.emptyList();
    }
}
