package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.audio.TrackQueue;
import com.hana.boombox.i18n.Lang;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

public class LoopCommand extends AbstractCommand {

    public LoopCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.loop", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerBoomboxSession session = plugin.getAudioManager().getOrCreateSession(player);
        TrackQueue queue = session.getTrackQueue();
        if (args.length > 0) {
            TrackQueue.LoopMode mode = switch (args[0].toLowerCase(Locale.ROOT)) {
                case "off", "none" -> TrackQueue.LoopMode.OFF;
                case "track", "song", "one" -> TrackQueue.LoopMode.TRACK;
                case "queue", "all", "playlist" -> TrackQueue.LoopMode.PLAYLIST;
                default -> null;
            };
            if (mode == null) {
                send(player, "general.usage", Lang.p("usage", "/" + label + " [off|track|queue]"));
                return;
            }
            queue.setLoopMode(mode);
        } else {
            queue.cycleLoopMode();
        }
        announce(plugin, player, queue.getLoopMode());
    }

    public static void announce(HanaBoombox plugin, Player player, TrackQueue.LoopMode mode) {
        plugin.getLang().send(player, "loop.changed", Lang.c("mode", plugin.getLang().get(player, mode.langKey())));
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        return args.length == 1 ? filter(List.of("off", "track", "queue"), args[0]) : List.of();
    }
}
