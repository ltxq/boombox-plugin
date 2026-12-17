package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.data.PlayerSettings;
import com.hana.boombox.i18n.Lang;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * ปิด/เปิดเสียงเพลงของผู้เล่นอื่น เฉพาะที่ตัวเองได้ยิน (ไม่กระทบคนอื่น)
 * /bbmute &lt;player|all&gt;  สลับสถานะ  ·  /bbmute  แสดงรายชื่อที่ปิดไว้
 */
public class MuteCommand extends AbstractCommand {

    public MuteCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.mute", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        PlayerSettings settings = plugin.getSettings().get(player.getUniqueId());

        if (args.length == 0) {
            List<String> names = new ArrayList<>();
            for (UUID id : settings.getMutedOwners()) {
                OfflinePlayer op = Bukkit.getOfflinePlayer(id);
                names.add(op.getName() != null ? op.getName() : id.toString().substring(0, 8));
            }
            if (settings.isMuteAll()) names.add(0, "*");
            if (names.isEmpty()) send(player, "mute.list-empty");
            else send(player, "mute.list", Lang.p("players", String.join(", ", names)));
            return;
        }

        if (args[0].equalsIgnoreCase("all") || args[0].equals("*")) {
            toggleAll(plugin, player);
            return;
        }

        Player target = Bukkit.getPlayerExact(args[0]);
        UUID targetId;
        String targetName;
        if (target != null) {
            targetId = target.getUniqueId();
            targetName = target.getName();
        } else {
            OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(args[0]);
            if (cached == null) {
                send(player, "general.player-not-found", Lang.p("player", args[0]));
                return;
            }
            targetId = cached.getUniqueId();
            targetName = cached.getName() != null ? cached.getName() : args[0];
        }
        if (targetId.equals(player.getUniqueId())) {
            send(player, "mute.self");
            return;
        }

        if (settings.getMutedOwners().remove(targetId)) {
            send(player, "mute.unmuted", Lang.p("player", targetName));
        } else {
            settings.getMutedOwners().add(targetId);
            send(player, "mute.muted", Lang.p("player", targetName));
        }
        plugin.getSettings().markDirty();
        refresh(plugin, targetId);
    }

    public static void toggleAll(HanaBoombox plugin, Player player) {
        PlayerSettings settings = plugin.getSettings().get(player.getUniqueId());
        settings.setMuteAll(!settings.isMuteAll());
        plugin.getSettings().markDirty();
        plugin.getLang().send(player, settings.isMuteAll() ? "mute.muted-all" : "mute.unmuted-all");
        for (PlayerBoomboxSession s : plugin.getAudioManager().getSessions()) s.refreshListenerFilter();
    }

    private static void refresh(HanaBoombox plugin, UUID owner) {
        PlayerBoomboxSession s = plugin.getAudioManager().getSession(owner);
        if (s != null) s.refreshListenerFilter();
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1) return List.of();
        List<String> names = new ArrayList<>();
        names.add("all");
        for (PlayerBoomboxSession s : plugin.getAudioManager().getSessions()) {
            Player p = Bukkit.getPlayer(s.getPlayerUuid());
            if (p != null && !p.equals(sender) && s.isPlaying()) names.add(p.getName());
        }
        return filter(names, args[0]);
    }
}
