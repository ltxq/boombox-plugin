package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

public class QueueCommand extends AbstractCommand {

    private static final int SHOWN = 10;

    public QueueCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.queue", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        AudioTrack current = session == null || session.isStopped() ? null : session.getAudioPlayer().getPlayingTrack();
        List<AudioTrack> queue = session == null ? List.of() : session.getTrackQueue().getQueue();

        Lang lang = lang();
        player.sendMessage(lang.get(player, "queue.header"));
        if (current == null && queue.isEmpty()) {
            player.sendMessage(lang.get(player, "queue.empty"));
            return;
        }
        if (current != null) {
            player.sendMessage(lang.get(player, "queue.now", Lang.p("title", current.getInfo().title),
                    Lang.p("duration", TimeFormat.format(current.getDuration()))));
        }
        player.sendMessage(lang.get(player, "queue.loop",
                Lang.c("mode", lang.get(player, session.getTrackQueue().getLoopMode().langKey()))));
        if (queue.isEmpty()) return;

        player.sendMessage(lang.get(player, "queue.next", Lang.p("count", queue.size())));
        for (int i = 0; i < Math.min(SHOWN, queue.size()); i++) {
            AudioTrack t = queue.get(i);
            player.sendMessage(lang.get(player, "queue.entry", Lang.p("index", i + 1),
                    Lang.p("title", t.getInfo().title), Lang.p("duration", TimeFormat.format(t.getDuration()))));
        }
        if (queue.size() > SHOWN) {
            player.sendMessage(lang.get(player, "queue.more", Lang.p("count", queue.size() - SHOWN)));
        }
    }
}
