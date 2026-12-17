package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ShuffleCommand implements CommandExecutor {

    private final HanaBoombox plugin;

    public ShuffleCommand(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("คำสั่งนี้ใช้ได้เฉพาะผู้เล่นในเกมเท่านั้น");
            return true;
        }

        if (!player.hasPermission("hanaboombox.shuffle")) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§cคุณไม่มีสิทธิ์ใช้งานคำสั่งนี้");
            return true;
        }

        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        int size = session == null ? 0 : session.getTrackQueue().getQueue().size();
        if (size < 2) {
            player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§7ต้องมีเพลงในคิวอย่างน้อย 2 เพลงจึงจะสลับได้");
            return true;
        }

        session.getTrackQueue().shuffle();
        player.sendMessage(plugin.getBoomboxConfig().getMessage("prefix", null) + "§dสลับลำดับเพลงในคิวแล้ว §7(" + size + " เพลง)");
        return true;
    }
}
