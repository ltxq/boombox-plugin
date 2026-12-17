package com.hana.boombox.util;

import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * อ่านขีดจำกัดตามแรงก์จาก permission เช่น
 * {@code hanaboombox.limit.radius.50}, {@code hanaboombox.limit.queue.100},
 * {@code hanaboombox.limit.duration.15} (นาที) หรือ {@code hanaboombox.limit.queue.unlimited}
 * ถ้ามีหลายค่าจะใช้ค่ามากที่สุด ถ้าไม่มีเลยใช้ค่าจาก config
 */
public final class PermissionLimits {

    public static final String PREFIX = "hanaboombox.limit.";
    public static final double UNLIMITED = Double.MAX_VALUE;

    private PermissionLimits() {}

    public static double radius(Player player, double fallback) {
        return resolve(granted(player), "radius", fallback);
    }

    public static int queue(Player player, int fallback) {
        double v = resolve(granted(player), "queue", fallback);
        return v >= Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) v;
    }

    /** @return ความยาวเพลงสูงสุด (มิลลิวินาที) หรือ 0 = ไม่จำกัด */
    public static long durationMillis(Player player, int fallbackMinutes) {
        double minutes = resolve(granted(player), "duration", fallbackMinutes);
        if (minutes >= UNLIMITED || minutes <= 0) return 0;
        return (long) (minutes * 60_000L);
    }

    public static double resolve(Collection<String> permissions, String type, double fallback) {
        String prefix = PREFIX + type + ".";
        double best = -1;
        for (String perm : permissions) {
            String p = perm.toLowerCase();
            if (!p.startsWith(prefix)) continue;
            String value = p.substring(prefix.length());
            if (value.equals("unlimited") || value.equals("*")) return UNLIMITED;
            try {
                best = Math.max(best, Double.parseDouble(value));
            } catch (NumberFormatException ignored) {}
        }
        return best >= 0 ? best : fallback;
    }

    private static List<String> granted(Player player) {
        List<String> list = new ArrayList<>();
        if (player == null) return list;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (info.getValue() && info.getPermission().startsWith(PREFIX)) {
                list.add(info.getPermission());
            }
        }
        return list;
    }
}
