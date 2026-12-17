package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.audio.TrackQueue;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class LoopCommand implements CommandExecutor, TabCompleter {

    private final HanaBoombox plugin;

    public LoopCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.loop")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        PlayerBoomboxSession session = plugin.getAudioManager().getOrCreateSession(player);

        TrackQueue.LoopMode newMode;
        if (args.length == 0) {
            newMode = session.getTrackQueue().cycleLoopMode();
        } else {
            String arg = args[0].toLowerCase();
            switch (arg) {
                case "song":
                case "track":
                case "1":
                    newMode = TrackQueue.LoopMode.TRACK;
                    break;
                case "all":
                case "playlist":
                    newMode = TrackQueue.LoopMode.PLAYLIST;
                    break;
                case "off":
                default:
                    newMode = TrackQueue.LoopMode.OFF;
                    break;
            }
            session.getTrackQueue().setLoopMode(newMode);
        }

        player.sendMessage(plugin.getBoomboxConfig().getMessage("loop-changed", Map.of("mode", newMode.getDisplayName())));
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("off", "song", "all");
        }
        return Collections.emptyList();
    }
}
