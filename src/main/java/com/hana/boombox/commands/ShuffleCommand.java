package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class ShuffleCommand extends AbstractCommand {

    public ShuffleCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.shuffle", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        shuffle(plugin, (Player) sender);
    }

    public static void shuffle(HanaBoombox plugin, Player player) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        int size = session == null ? 0 : session.getTrackQueue().getQueue().size();
        if (size < 2) {
            plugin.getLang().send(player, "shuffle.too-small");
            return;
        }
        session.getTrackQueue().shuffle();
        plugin.getLang().send(player, "shuffle.done", Lang.p("count", size));
    }
}
