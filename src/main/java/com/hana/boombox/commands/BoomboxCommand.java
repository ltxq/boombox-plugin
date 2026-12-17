package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.i18n.Lang;
import com.hana.boombox.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * /boombox: ผู้เล่นเปิดเมนู ส่วนคอนโซลแสดงวิธีใช้
 * คำสั่งย่อย: help, status, reload, oauth, lang, lock, unlock และชื่อคำสั่งอื่นของปลั๊กอิน (เช่น /boombox skip)
 */
public class BoomboxCommand extends AbstractCommand {

    public static final String ADMIN = "hanaboombox.admin";

    private static final Map<String, String> FORWARD = Map.ofEntries(
            Map.entry("play", "play"), Map.entry("stop", "stopsong"), Map.entry("pause", "pause"),
            Map.entry("skip", "skip"), Map.entry("queue", "queue"), Map.entry("shuffle", "shuffle"),
            Map.entry("loop", "loop"), Map.entry("volume", "volume"), Map.entry("radius", "distancesong"),
            Map.entry("np", "nowplaying"), Map.entry("seek", "seek"), Map.entry("search", "bsearch"),
            Map.entry("mute", "bbmute"), Map.entry("lyrics", "lyrics"), Map.entry("playlist", "playlist"));

    public BoomboxCommand(HanaBoombox plugin) {
        super(plugin, null, false);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        if (args.length == 0) {
            if (sender instanceof Player player && player.hasPermission("hanaboombox.gui")) {
                plugin.getMenu().open(player);
            } else {
                help(sender);
            }
            return;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "help", "info", "?" -> help(sender);
            case "gui", "menu" -> {
                if (!(sender instanceof Player player)) {
                    send(sender, "general.player-only");
                } else if (!player.hasPermission("hanaboombox.gui")) {
                    send(sender, "general.no-permission");
                } else {
                    plugin.getMenu().open(player);
                }
            }
            case "lang", "language" -> language(sender, args);
            case "status" -> { if (admin(sender)) status(sender); }
            case "reload" -> {
                if (admin(sender)) {
                    plugin.reloadAll();
                    send(sender, "general.reloaded");
                }
            }
            case "oauth", "auth" -> { if (admin(sender)) plugin.getAudioManager().startYoutubeOauth(sender); }
            case "lock", "off" -> { if (admin(sender)) setLocked(plugin, sender, true); }
            case "unlock", "on" -> { if (admin(sender)) setLocked(plugin, sender, false); }
            case "toggle" -> { if (admin(sender)) setLocked(plugin, sender, plugin.getBoomboxConfig().isBoomboxEnabled()); }
            default -> forward(sender, sub, args);
        }
    }

    private boolean admin(CommandSender sender) {
        if (sender.hasPermission(ADMIN)) return true;
        send(sender, "general.no-permission");
        return false;
    }

    private void forward(CommandSender sender, String sub, String[] args) {
        String target = FORWARD.get(sub);
        PluginCommand cmd = target == null ? null : plugin.getCommand(target);
        if (cmd == null || !(cmd.getExecutor() instanceof TabExecutor executor)) {
            send(sender, "general.unknown-subcommand", Lang.p("input", args[0]));
            return;
        }
        executor.onCommand(sender, cmd, target, Arrays.copyOfRange(args, 1, args.length));
    }

    private void help(CommandSender sender) {
        lang().sendLines(sender, "help.player", Lang.p("version", plugin.getPluginMeta().getVersion()));
        if (sender.hasPermission(ADMIN)) lang().sendLines(sender, "help.admin");
    }

    private void language(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            send(sender, "general.player-only");
            return;
        }
        if (args.length < 2) {
            send(player, "general.usage", Lang.p("usage", "/boombox lang <th|en|ja|auto>"));
            return;
        }
        var settings = plugin.getSettings().get(player.getUniqueId());
        if (args[1].equalsIgnoreCase("auto")) {
            settings.setLanguage(null);
            plugin.getSettings().markDirty();
            send(player, "language.auto");
            return;
        }
        String code = Lang.normalize(args[1]);
        if (code == null) {
            send(player, "language.invalid");
            return;
        }
        settings.setLanguage(code);
        plugin.getSettings().markDirty();
        send(player, "language.set", Lang.c("language", lang().get(player, "language.name." + code)));
        plugin.getAudioManager().refreshDisplays(player.getUniqueId());
    }

    public static void setLocked(HanaBoombox plugin, CommandSender sender, boolean locked) {
        plugin.getBoomboxConfig().setBoomboxEnabled(!locked);
        if (locked) plugin.getAudioManager().stopNonAdminSessions();
        plugin.getLang().send(sender, locked ? "admin.locked" : "admin.unlocked");
    }

    private void status(CommandSender sender) {
        Lang lang = lang();
        var cfg = plugin.getBoomboxConfig();
        var audio = plugin.getAudioManager();
        var on = lang.get(sender, "general.on");
        var off = lang.get(sender, "general.off");

        sender.sendMessage(lang.get(sender, "admin.status.header"));
        sender.sendMessage(lang.get(sender, "admin.status.version",
                Lang.p("version", plugin.getPluginMeta().getVersion()),
                Lang.p("platform", (Tasks.isFolia() ? "Folia " : "") + Bukkit.getName() + " " + Bukkit.getMinecraftVersion())));
        sender.sendMessage(lang.get(sender, "admin.status.voicechat",
                Lang.c("state", plugin.getVoiceChatIntegration().isAvailable() ? on : off)));
        if (audio.isYoutubeBlocked()) {
            sender.sendMessage(lang.get(sender, "admin.status.youtube-blocked",
                    Lang.p("minutes", Math.max(1, audio.youtubeBlockRemainingMillis() / 60000))));
        } else {
            sender.sendMessage(lang.get(sender, "admin.status.youtube-ok"));
        }
        boolean oauth = !cfg.getYoutubeOauthRefreshToken().isEmpty();
        sender.sendMessage(lang.get(sender, "admin.status.unblock",
                Lang.c("oauth", oauth ? on : off),
                Lang.c("potoken", !cfg.getYoutubePoToken().isEmpty() ? on : off),
                Lang.c("proxy", !cfg.getYoutubeProxy().isEmpty() ? on : off)));
        sender.sendMessage(lang.get(sender, "admin.status.sessions",
                Lang.p("playing", audio.countPlaying()), Lang.p("active", audio.getSessions().size())));
        sender.sendMessage(lang.get(sender, "admin.status.integrations",
                Lang.c("papi", plugin.isPlaceholderApiHooked() ? on : off),
                Lang.c("worldguard", plugin.getZones().isWorldGuardHooked() ? on : off)));
        sender.sendMessage(lang.get(sender, "admin.status.language",
                Lang.c("language", lang.get(sender, "language.name." + lang.getDefaultLanguage()))));
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length == 1) {
            List<String> opts = new ArrayList<>(List.of("help", "gui", "lang"));
            for (Map.Entry<String, String> e : FORWARD.entrySet()) {
                PluginCommand cmd = plugin.getCommand(e.getValue());
                if (cmd != null && cmd.getExecutor() instanceof AbstractCommand ac
                        && (ac.getPermission() == null || sender.hasPermission(ac.getPermission()))) {
                    opts.add(e.getKey());
                }
            }
            if (sender.hasPermission(ADMIN)) opts.addAll(List.of("status", "reload", "oauth", "lock", "unlock"));
            return filter(opts.stream().sorted().toList(), args[0]);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("lang") || args[0].equalsIgnoreCase("language"))) {
            return filter(List.of("th", "en", "ja", "auto"), args[1]);
        }
        String target = FORWARD.get(args[0].toLowerCase(Locale.ROOT));
        PluginCommand cmd = target == null ? null : plugin.getCommand(target);
        if (cmd != null && cmd.getTabCompleter() != null) {
            List<String> r = cmd.getTabCompleter().onTabComplete(sender, cmd, target, Arrays.copyOfRange(args, 1, args.length));
            return r == null ? List.of() : r;
        }
        return List.of();
    }
}
