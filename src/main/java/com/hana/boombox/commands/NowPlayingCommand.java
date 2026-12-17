package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

public class NowPlayingCommand extends AbstractCommand {

    public NowPlayingCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.nowplaying", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = playingSession(player);
        if (session == null) return;
        AudioTrack track = session.getAudioPlayer().getPlayingTrack();
        String uri = track.getInfo().uri;
        for (Component line : lang().lines(player, "nowplaying.lines",
                Lang.p("title", track.getInfo().title),
                Lang.p("artist", track.getInfo().author == null ? "" : track.getInfo().author),
                Lang.p("bar", TimeFormat.bar(track.getPosition(), track.getDuration(), 20)),
                Lang.p("position", TimeFormat.format(track.getPosition())),
                Lang.p("duration", TimeFormat.format(track.getDuration())))) {
            if (uri != null && uri.startsWith("http")) line = line.clickEvent(ClickEvent.openUrl(uri));
            player.sendMessage(line);
        }
    }
}
