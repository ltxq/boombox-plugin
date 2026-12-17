package com.hana.boombox.integration;

import com.hana.boombox.HanaBoombox;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/** ตรวจว่าเปิดเพลงที่ตำแหน่งนี้ได้หรือไม่ (โลกที่ปิดไว้ใน config + flag ของ WorldGuard) */
public class ZoneGuard {

    public static final String BYPASS_PERMISSION = "hanaboombox.bypass.zones";

    private final HanaBoombox plugin;
    private WorldGuardHook worldGuard;

    public ZoneGuard(HanaBoombox plugin) {
        this.plugin = plugin;
    }

    /** ต้องเรียกใน onLoad เพราะ WorldGuard รับลงทะเบียน flag ได้ก่อนเปิดใช้งานเท่านั้น */
    public void registerFlags() {
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) return;
        try {
            worldGuard = WorldGuardHook.register(plugin.getLogger());
        } catch (Throwable t) {
            plugin.getLogger().warning("[Boombox] WorldGuard hook failed: " + t.getMessage());
            worldGuard = null;
        }
    }

    public boolean isWorldGuardHooked() {
        return worldGuard != null && plugin.getBoomboxConfig().isWorldGuardEnabled();
    }

    public boolean canPlayAt(Player player, Location location) {
        if (player.hasPermission(BYPASS_PERMISSION)) return true;
        if (location == null || location.getWorld() == null) return true;
        if (plugin.getBoomboxConfig().isWorldDisabled(location.getWorld().getName())) return false;
        if (isWorldGuardHooked()) {
            try {
                return worldGuard.allows(player, location);
            } catch (Throwable t) {
                return true;
            }
        }
        return true;
    }

    /** ใช้แสดงข้อความ: ถูกห้ามเพราะโลก (true) หรือเพราะ region (false) */
    public boolean isWorldBlocked(Location location) {
        return location != null && location.getWorld() != null
                && plugin.getBoomboxConfig().isWorldDisabled(location.getWorld().getName());
    }
}
