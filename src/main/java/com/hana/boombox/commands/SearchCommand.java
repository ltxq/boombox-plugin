package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.List;

/** ค้นหาแล้วแสดงผล 5 อันดับให้คลิกเลือกเล่น */
public class SearchCommand extends AbstractCommand {

    private static final int RESULTS = 5;

    public SearchCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.search", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        if (args.length == 0) {
            send(player, "general.usage", Lang.p("usage", "/" + label + " <query>"));
            return;
        }
        String query = String.join(" ", args);
        send(player, "search.searching", Lang.p("query", query));
        plugin.getAudioManager().search(player, query, RESULTS, results -> show(player, results));
    }

    private void show(Player player, List<AudioTrack> results) {
        Lang lang = lang();
        if (results.isEmpty()) {
            lang.send(player, "playback.no-results");
            return;
        }
        player.sendMessage(lang.get(player, "search.header"));
        Component hover = lang.get(player, "search.hover");
        for (int i = 0; i < results.size(); i++) {
            AudioTrack t = results.get(i);
            Component line = lang.get(player, "search.entry", Lang.p("index", i + 1),
                    Lang.p("title", t.getInfo().title),
                    Lang.p("artist", t.getInfo().author == null ? "" : t.getInfo().author),
                    Lang.p("duration", TimeFormat.format(t.getDuration())));
            String uri = t.getInfo().uri;
            if (uri != null) {
                line = line.clickEvent(ClickEvent.runCommand("/play " + uri)).hoverEvent(HoverEvent.showText(hover));
            }
            player.sendMessage(line);
        }
        player.sendMessage(lang.get(player, "search.footer"));
    }
}
