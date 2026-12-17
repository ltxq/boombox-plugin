package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class PauseCommand extends AbstractCommand {

    public PauseCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.pause", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        PlayerBoomboxSession session = playingSession((Player) sender);
        if (session != null) session.togglePause();
    }
}
