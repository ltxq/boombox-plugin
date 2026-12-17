package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.data.PlayerSettings;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

/** เปิด/ปิดการแสดงเนื้อเพลงของตัวเอง */
public class LyricsCommand extends AbstractCommand {

    public LyricsCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.lyrics", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        toggle(plugin, (Player) sender);
    }

    public static void toggle(HanaBoombox plugin, Player player) {
        PlayerSettings s = plugin.getSettings().get(player.getUniqueId());
        s.setLyrics(!s.isLyrics());
        plugin.getSettings().markDirty();
        plugin.getLang().send(player, s.isLyrics() ? "lyrics.enabled" : "lyrics.disabled");
    }
}
