package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.data.PlaylistStore;
import com.hana.boombox.i18n.Lang;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.kyori.adventure.text.event.ClickEvent;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** /playlist [list] | save &lt;name&gt; | load &lt;name&gt; | delete &lt;name&gt; */
public class PlaylistCommand extends AbstractCommand {

    public PlaylistCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.playlist", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        String sub = args.length == 0 ? "list" : args[0].toLowerCase();
        if (sub.equals("list")) {
            list(player);
            return;
        }
        if (args.length < 2) {
            send(player, "general.usage", Lang.p("usage", "/" + label + " <save|load|delete> <name>"));
            return;
        }
        String name = PlaylistStore.normalizeName(args[1]);
        if (name == null) {
            send(player, "playlist.invalid-name");
            return;
        }
        switch (sub) {
            case "save" -> save(player, name);
            case "load", "play" -> load(player, name);
            case "delete", "remove" -> delete(player, name);
            default -> send(player, "general.usage", Lang.p("usage", "/" + label + " <save|load|delete> <name>"));
        }
    }

    private void list(Player player) {
        Map<String, Integer> lists = plugin.getPlaylists().list(player.getUniqueId());
        if (lists.isEmpty()) {
            send(player, "playlist.empty");
            return;
        }
        player.sendMessage(lang().get(player, "playlist.header"));
        lists.forEach((name, count) -> player.sendMessage(lang()
                .get(player, "playlist.entry", Lang.p("name", name), Lang.p("count", count))
                .clickEvent(ClickEvent.runCommand("/playlist load " + name))));
    }

    private void save(Player player, String name) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        List<AudioTrack> tracks = session == null || session.isStopped() ? List.of() : session.getTrackQueue().snapshot();
        List<PlaylistStore.Entry> entries = new ArrayList<>();
        int max = plugin.getBoomboxConfig().getMaxPlaylistSize();
        for (AudioTrack t : tracks) {
            if (t.getInfo().uri == null || entries.size() >= max) continue;
            entries.add(new PlaylistStore.Entry(t.getInfo().title, t.getInfo().uri));
        }
        if (entries.isEmpty()) {
            send(player, "playlist.nothing-to-save");
            return;
        }
        Map<String, Integer> existing = plugin.getPlaylists().list(player.getUniqueId());
        int limit = plugin.getBoomboxConfig().getMaxPlaylists();
        if (!existing.containsKey(name) && existing.size() >= limit) {
            send(player, "playlist.limit", Lang.p("max", limit));
            return;
        }
        plugin.getTasks().async(() -> {
            if (plugin.getPlaylists().save(player.getUniqueId(), name, entries)) {
                send(player, "playlist.saved", Lang.p("name", name), Lang.p("count", entries.size()));
            }
        });
    }

    private void load(Player player, String name) {
        if (!PlayCommand.canStartMusic(plugin, player)) return;
        List<PlaylistStore.Entry> entries = plugin.getPlaylists().get(player.getUniqueId(), name);
        if (entries == null) {
            send(player, "playlist.not-found", Lang.p("name", name));
            return;
        }
        List<String> uris = entries.stream().map(PlaylistStore.Entry::uri).toList();
        PlayerBoomboxSession session = plugin.getAudioManager().getOrCreateSession(player);
        session.prepareForPlayback();
        plugin.getAudioManager().loadUris(player, uris, tracks -> {
            int added = plugin.getAudioManager().enqueueTracks(session, tracks);
            send(player, "playlist.loaded", Lang.p("name", name), Lang.p("count", added));
        });
    }

    private void delete(Player player, String name) {
        if (plugin.getPlaylists().delete(player.getUniqueId(), name)) {
            send(player, "playlist.deleted", Lang.p("name", name));
        } else {
            send(player, "playlist.not-found", Lang.p("name", name));
        }
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) return filter(List.of("list", "save", "load", "delete"), args[0]);
        if (args.length == 2 && sender instanceof Player p && !args[0].equalsIgnoreCase("save")) {
            return filter(new ArrayList<>(plugin.getPlaylists().list(p.getUniqueId()).keySet()), args[1]);
        }
        return List.of();
    }
}
