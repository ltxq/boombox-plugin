package com.hana.boombox.commands;

import com.hana.boombox.HanaBoombox;
import com.hana.boombox.audio.PlayerBoomboxSession;
import com.hana.boombox.i18n.Lang;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class DistanceCommand extends AbstractCommand {

    public DistanceCommand(HanaBoombox plugin) {
        super(plugin, "hanaboombox.distance", true);
    }

    @Override
    protected void execute(CommandSender sender, String label, String[] args) {
        Player player = (Player) sender;
        float min = (float) plugin.getBoomboxConfig().getMinRadius();
        float max = plugin.getAudioManager().maxRadiusFor(player);

        if (args.length == 0) {
            float current = plugin.getAudioManager().getPlayerRadius(player.getUniqueId());
            Lang lang = lang();
            send(player, "radius.current", Lang.c("radius", current <= 0
                    ? lang.get(player, "radius.private")
                    : lang.get(player, "radius.blocks", Lang.p("radius", PlayerBoomboxSession.formatRadius(current)))));
            send(player, "radius.range", Lang.p("min", PlayerBoomboxSession.formatRadius(Math.max(min, 0))),
                    Lang.p("max", PlayerBoomboxSession.formatRadius(max)));
            return;
        }
        apply(plugin, player, args[0]);
    }

    /** ตั้งระยะเสียงจากข้อความ ("private", "0", "15") @return true ถ้าสำเร็จ */
    public static boolean apply(HanaBoombox plugin, Player player, String input) {
        Lang lang = plugin.getLang();
        float min = (float) plugin.getBoomboxConfig().getMinRadius();
        float max = plugin.getAudioManager().maxRadiusFor(player);

        PlayerBoomboxSession session = plugin.getAudioManager().getSession(player.getUniqueId());
        if (session != null && !session.isStopped()
                && (session.getAudioPlayer().getPlayingTrack() != null || !session.getTrackQueue().isEmpty())) {
            lang.send(player, "radius.locked-while-playing");
            return false;
        }

        String in = input.toLowerCase(Locale.ROOT);
        float radius;
        if (in.equals("0") || in.equals("private") || in.equals("self") || in.equals("ส่วนตัว")) {
            if (min > 0) {
                lang.send(player, "radius.private-not-allowed", Lang.p("min", PlayerBoomboxSession.formatRadius(min)));
                return false;
            }
            radius = 0f;
        } else {
            try {
                radius = Float.parseFloat(in);
            } catch (NumberFormatException e) {
                radius = Float.NaN;
            }
            if (Float.isNaN(radius) || radius < Math.max(min, 1f) || radius > max) {
                lang.send(player, "radius.invalid", Lang.p("min", PlayerBoomboxSession.formatRadius(Math.max(min, 1f))),
                        Lang.p("max", PlayerBoomboxSession.formatRadius(max)));
                return false;
            }
        }

        plugin.getAudioManager().setPlayerRadius(player.getUniqueId(), radius);
        if (radius <= 0) {
            lang.send(player, "radius.set-private");
        } else {
            lang.send(player, "radius.set", Lang.p("radius", PlayerBoomboxSession.formatRadius(radius)));
        }
        return true;
    }

    @Override
    protected List<String> complete(CommandSender sender, String[] args) {
        if (args.length != 1 || !(sender instanceof Player player)) return List.of();
        float min = (float) plugin.getBoomboxConfig().getMinRadius();
        float max = plugin.getAudioManager().maxRadiusFor(player);
        List<String> out = new ArrayList<>();
        if (min <= 0) out.add("private");
        for (int r : new int[]{5, 10, 20, 50, 100, 200, 500}) {
            if (r >= min && r <= max) out.add(String.valueOf(r));
        }
        return filter(out, args[0]);
    }
}
