package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Map;

public class VolumeCommand implements CommandExecutor, TabCompleter {

    private final HanaBoombox plugin;

    public VolumeCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.volume")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        PlayerBoomboxSession session = plugin.getAudioManager().getOrCreateSession(player);

        if (args.length == 0) {
            int currentVol = (int) (session.getTargetVolume() * 100);
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§eระดับเสียงปัจจุบัน: §f" + currentVol + "% §7(ปรับได้ด้วย /volume <1-100>)");
            return true;
        }

        try {
            int vol = Integer.parseInt(args[0]);
            if (vol < 1 || vol > 100) {
                player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cกรุณาระบุระดับเสียงระหว่าง 1 ถึง 100");
                return true;
            }

            session.setTargetVolume(vol / 100.0f);
            player.sendMessage(plugin.getBoomboxConfig().getMessage("volume-changed", Map.of("volume", String.valueOf(vol))));
        } catch (NumberFormatException e) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cระดับเสียงต้องเป็นตัวเลขจำนวนเต็ม");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return List.of("25", "50", "75", "100");
        }
        return Collections.emptyList();
    }
}
