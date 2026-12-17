package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** ฐานของคำสั่ง: ตรวจสิทธิ์/ผู้เล่น และส่งข้อความผ่านระบบภาษา */
public abstract class AbstractCommand implements TabExecutor {

    protected final HanaBoombox plugin;
    private final String permission;
    private final boolean playerOnly;

    protected AbstractCommand(HanaBoombox plugin, String permission, boolean playerOnly) {
        this.plugin = plugin;
        this.permission = permission;
        this.playerOnly = playerOnly;
    }

    @Override
    public final boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (playerOnly && !(sender instanceof Player)) {
            lang().send(sender, "general.player-only");
            return true;
        }
        if (permission != null && !sender.hasPermission(permission)) {
            lang().send(sender, "general.no-permission");
            return true;
        }
        execute(sender, label, args);
        return true;
    }

    protected abstract void execute(CommandSender sender, String label, String[] args);

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (permission != null && !sender.hasPermission(permission)) return List.of();
        return complete(sender, args);
    }

    protected List<String> complete(CommandSender sender, String[] args) {
        return List.of();
    }

    public String getPermission() {
        return permission;
    }

    // ---------- helpers ----------

    protected Lang lang() {
        return plugin.getLang();
    }

    protected void send(CommandSender to, String key, TagResolver... placeholders) {
        lang().send(to, key, placeholders);
    }

    /** เซสชันที่กำลังเล่นอยู่ หรือแจ้ง "ไม่มีเพลงที่กำลังเล่น" แล้วคืน null */
    protected PlayerBoomboxSession playingSession(Player player) {
        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session == null || session.isStopped() || session.getAudioPlayer().getPlayingTrack() == null) {
            send(player, "playback.nothing-playing");
            return null;
        }
        return session;
    }

    protected static List<String> filter(List<String> options, String input) {
        String in = input.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(in)).toList();
    }
}
