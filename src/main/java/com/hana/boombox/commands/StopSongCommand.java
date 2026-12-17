package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class StopSongCommand extends AbstractCommand {

    public StopSongCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.stop", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session == null || session.isStopped()) {
            send(player, "playback.nothing-playing");
            return;
        }
        session.stop(true);
    }
}
