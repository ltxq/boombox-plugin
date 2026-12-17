package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class SkipCommand extends AbstractCommand {

    public SkipCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.skip", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = playingSession(player);
        if (session == null) return;
        AudioTrack current = session.getAudioPlayer().getPlayingTrack();
        if (current != null) send(player, "playback.skipped", Lang.p("title", current.getInfo().title));
        session.skip();
    }
}
