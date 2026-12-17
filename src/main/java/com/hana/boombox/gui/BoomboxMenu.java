package com.hana.boombox.gui;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.audio.TrackQueue;
import com.hana.boombox.commands.DistanceCommand;
import com.hana.boombox.commands.LoopCommand;
import com.hana.boombox.commands.LyricsCommand;
import com.hana.boombox.commands.MuteCommand;
import com.hana.boombox.commands.ShuffleCommand;
import com.hana.boombox.data.PlayerSettings;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.TimeFormat;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/** เมนูควบคุมเพลง (/boombox) */
public class BoomboxMenu implements Listener {

    private static final int SIZE = 45;
    private static final int NOW = 4;
    private static final int SHUFFLE = 19, PAUSE = 20, SKIP = 21, STOP = 22, LOOP = 23, VOLUME = 24, RADIUS = 25;
    private static final int QUEUE = 29, LYRICS = 30, BOSSBAR = 31, MUTE_ALL = 32, LANGUAGE = 33;
    private static final int CLOSE = 40;
    private static final String[] LANG_CYCLE = {"th", "en", "ja", null};

    private final HanaBoombox plugin;

    public BoomboxMenu(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    private static final class Holder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    public void open(Player player) {
        Holder holder = new Holder();
        Inventory inv = Bukkit.createInventory(holder, SIZE, plugin.getLang().get(player, "gui.title"));
        holder.inventory = inv;
        render(player, inv);
        player.openInventory(inv);
    }

    private void render(Player player, Inventory inv) {
        Lang lang = plugin.getLang();
        PlayerSettings settings = plugin.getSettings().get(player.getUniqueId());
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        AudioTrack track = session == null || session.isStopped() ? null : session.getAudioPlayer().getPlayingTrack();
        boolean paused = session != null && session.isPaused();

        ItemStack filler = item(Material.GRAY_STAINED_GLASS_PANE, Component.empty(), List.of());
        for (int i = 0; i < SIZE; i++) inv.setItem(i, filler);

        if (track != null) {
            TagResolver[] p = {
                    Lang.p("title", track.getInfo().title),
                    Lang.p("artist", track.getInfo().author == null ? "" : track.getInfo().author),
                    Lang.p("bar", TimeFormat.bar(track.getPosition(), track.getDuration(), 20)),
                    Lang.p("position", TimeFormat.format(track.getPosition())),
                    Lang.p("duration", TimeFormat.format(track.getDuration()))};
            inv.setItem(NOW, item(Material.JUKEBOX, lang.get(player, "gui.now-playing", p), lang.lines(player, "gui.now-playing-lore", p)));
        } else {
            inv.setItem(NOW, item(Material.JUKEBOX, lang.get(player, "gui.idle"), lang.lines(player, "gui.idle-lore")));
        }

        inv.setItem(SHUFFLE, item(Material.ENDER_PEARL, lang.get(player, "gui.shuffle"), List.of()));
        inv.setItem(PAUSE, paused
                ? item(Material.LIME_DYE, lang.get(player, "gui.resume"), List.of())
                : item(Material.YELLOW_DYE, lang.get(player, "gui.pause"), List.of()));
        inv.setItem(SKIP, item(Material.SPECTRAL_ARROW, lang.get(player, "gui.skip"), List.of()));
        inv.setItem(STOP, item(Material.BARRIER, lang.get(player, "gui.stop"), List.of()));

        TrackQueue.LoopMode loop = session == null ? TrackQueue.LoopMode.OFF : session.getTrackQueue().getLoopMode();
        inv.setItem(LOOP, item(Material.CLOCK, lang.get(player, "gui.loop", Lang.c("mode", lang.get(player, loop.langKey()))),
                lang.lines(player, "gui.click-to-toggle")));

        int volume = Math.round((session != null ? session.getTargetVolume()
                : settings.getVolume() != null ? settings.getVolume() : (float) plugin.getBoomboxConfig().getDefaultVolume()) * 100);
        inv.setItem(VOLUME, item(Material.NOTE_BLOCK, lang.get(player, "gui.volume", Lang.p("volume", volume)),
                lang.lines(player, "gui.volume-lore")));

        float radius = plugin.getAudioManager().getPlayerRadius(player.getUniqueId());
        Component radiusLabel = radius <= 0 ? lang.get(player, "radius.private")
                : lang.get(player, "radius.blocks", Lang.p("radius", PlayerBoomboxSession.formatRadius(radius)));
        inv.setItem(RADIUS, item(Material.SPYGLASS, lang.get(player, "gui.radius", Lang.c("radius", radiusLabel)),
                lang.lines(player, "gui.radius-lore")));

        int queued = session == null ? 0 : session.getTrackQueue().getQueue().size();
        inv.setItem(QUEUE, item(Material.BOOK, lang.get(player, "gui.queue", Lang.p("count", queued)), List.of()));
        inv.setItem(LYRICS, toggle(player, Material.WRITABLE_BOOK, "gui.lyrics", settings.isLyrics()));
        inv.setItem(BOSSBAR, toggle(player, Material.DRAGON_HEAD, "gui.bossbar", settings.isBossBar()));
        inv.setItem(MUTE_ALL, toggle(player, Material.GRAY_DYE, "gui.mute-all", settings.isMuteAll()));
        inv.setItem(LANGUAGE, item(Material.GLOBE_BANNER_PATTERN, lang.get(player, "gui.language",
                Lang.c("language", lang.get(player, "language.name." + lang.languageOf(player)))),
                lang.lines(player, "gui.click-to-toggle")));
        inv.setItem(CLOSE, item(Material.OAK_DOOR, lang.get(player, "gui.close"), List.of()));
    }

    private ItemStack toggle(Player player, Material material, String key, boolean state) {
        Lang lang = plugin.getLang();
        return item(material, lang.get(player, key, Lang.c("state", lang.get(player, state ? "general.on" : "general.off"))),
                lang.lines(player, "gui.click-to-toggle"));
    }

    private static ItemStack item(Material material, Component name, List<Component> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(name.decoration(TextDecoration.ITALIC, false));
        List<Component> clean = new ArrayList<>();
        for (Component c : lore) clean.add(c.decoration(TextDecoration.ITALIC, false));
        meta.lore(clean);
        meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);
        return stack;
    }

    // ---------------------------------------------------------------------

    @EventHandler(ignoreCancelled = true)
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder(false) instanceof Holder) event.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder(false) instanceof Holder)) return;
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() != event.getView().getTopInventory()) return;

        int slot = event.getRawSlot();
        boolean right = event.getClick() == ClickType.RIGHT || event.getClick() == ClickType.SHIFT_RIGHT;
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        boolean playing = session != null && !session.isStopped() && session.getAudioPlayer().getPlayingTrack() != null;

        switch (slot) {
            case PAUSE -> {
                if (!check(player, "hanaboombox.pause")) return;
                if (playing) session.togglePause(); else plugin.getLang().send(player, "playback.nothing-playing");
            }
            case SKIP -> run(player, "skip");
            case STOP -> run(player, "stopsong");
            case SHUFFLE -> { if (check(player, "hanaboombox.shuffle")) ShuffleCommand.shuffle(plugin, player); }
            case LOOP -> {
                if (!check(player, "hanaboombox.loop")) return;
                PlayerBoomboxSession s = plugin.getAudioManager().getOrCreateSession(player);
                LoopCommand.announce(plugin, player, s.getTrackQueue().cycleLoopMode());
            }
            case VOLUME -> {
                if (!check(player, "hanaboombox.volume")) return;
                PlayerBoomboxSession s = plugin.getAudioManager().getOrCreateSession(player);
                int v = Math.round(s.getTargetVolume() * 100) + (right ? -10 : 10);
                s.setTargetVolume(Math.max(1, Math.min(100, v)) / 100f);
            }
            case RADIUS -> {
                if (!check(player, "hanaboombox.distance")) return;
                float r = plugin.getAudioManager().getPlayerRadius(player.getUniqueId());
                float next = right ? r - 5 : (r <= 0 ? 5 : r + 5);
                float min = (float) plugin.getBoomboxConfig().getMinRadius();
                if (next < Math.max(min, 1)) next = min <= 0 ? 0 : min;
                next = Math.min(next, plugin.getAudioManager().maxRadiusFor(player));
                DistanceCommand.apply(plugin, player, next <= 0 ? "private" : PlayerBoomboxSession.formatRadius(next));
            }
            case QUEUE -> {
                player.closeInventory();
                run(player, "queue");
                return;
            }
            case LYRICS -> LyricsCommand.toggle(plugin, player);
            case BOSSBAR -> {
                PlayerSettings s = plugin.getSettings().get(player.getUniqueId());
                s.setBossBar(!s.isBossBar());
                plugin.getSettings().markDirty();
                plugin.getLang().send(player, s.isBossBar() ? "bossbar.enabled" : "bossbar.disabled");
                if (session != null) session.refreshBossBar();
            }
            case MUTE_ALL -> { if (check(player, "hanaboombox.mute")) MuteCommand.toggleAll(plugin, player); }
            case LANGUAGE -> cycleLanguage(player);
            case CLOSE -> {
                player.closeInventory();
                return;
            }
            default -> {
                return;
            }
        }
        // วาดใหม่หลังสถานะเปลี่ยน (ชื่อเมนูคงเดิมจนกว่าจะเปิดใหม่)
        render(player, event.getInventory());
    }

    private void cycleLanguage(Player player) {
        PlayerSettings s = plugin.getSettings().get(player.getUniqueId());
        String current = s.getLanguage();
        int idx = 0;
        for (int i = 0; i < LANG_CYCLE.length; i++) {
            if (java.util.Objects.equals(LANG_CYCLE[i], current)) idx = i;
        }
        String next = LANG_CYCLE[(idx + 1) % LANG_CYCLE.length];
        s.setLanguage(next);
        plugin.getSettings().markDirty();
        if (next == null) {
            plugin.getLang().send(player, "language.auto");
        } else {
            plugin.getLang().send(player, "language.set", Lang.c("language", plugin.getLang().get(player, "language.name." + next)));
        }
        plugin.getAudioManager().refreshDisplays(player.getUniqueId());
    }

    private boolean check(Player player, String permission) {
        if (player.hasPermission(permission)) return true;
        plugin.getLang().send(player, "general.no-permission");
        return false;
    }

    private void run(Player player, String command) {
        var cmd = plugin.getCommand(command);
        if (cmd == null) return;
        // AbstractCommand ตรวจสิทธิ์และแจ้งข้อความเอง
        cmd.getExecutor().onCommand(player, cmd, command, new String[0]);
    }
}
