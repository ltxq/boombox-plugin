package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class SeekCommand extends AbstractCommand {

    public SeekCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.seek", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            send(player, "general.usage", Lang.p("usage", "/" + label + " <1:30 | +10 | -10>"));
            return;
        }
        PlayerBoomboxSession session = playingSession(player);
        if (session == null) return;
        AudioTrack track = session.getAudioPlayer().getPlayingTrack();

        String in = args[0];
        long target;
        if (in.startsWith("+") || in.startsWith("-")) {
            long delta = TimeFormat.parse(in.substring(1));
            target = delta < 0 ? -1 : track.getPosition() + (in.startsWith("+") ? delta : -delta);
            if (delta >= 0) target = Math.max(0, target);
        } else {
            target = TimeFormat.parse(in);
        }
        if (target < 0) {
            send(player, "seek.invalid");
            return;
        }
        if (!session.seek(target)) {
            send(player, "seek.not-seekable");
            return;
        }
        send(player, "seek.done", Lang.p("position", TimeFormat.format(Math.min(target, track.getDuration()))));
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        return args.length == 1 ? filter(List.of("+10", "-10", "+30", "0:00"), args[0]) : List.of();
    }
}
