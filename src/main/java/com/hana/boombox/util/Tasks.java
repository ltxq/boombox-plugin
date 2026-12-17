package com.hana.boombox.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Entity;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * ตัวจัดตารางงานที่ใช้ได้ทั้ง Paper และ Folia
 *
 * <p>ใช้ scheduler แบบ region ของ Paper (มีตั้งแต่ 1.20) ซึ่งบน Paper ปกติจะรันบน main thread
 * และบน Folia จะรันบนเธรดของ region ที่ถูกต้องให้อัตโนมัติ
 */
public final class Tasks {

    private static final boolean FOLIA = classExists("io.papermc.paper.threadedregions.RegionizedServer");

    private final Plugin plugin;

    public Tasks(Plugin plugin) {
        this.plugin = plugin;
    }

    public static boolean isFolia() {
        return FOLIA;
    }

    /** งานที่ไม่ผูกกับ entity/ตำแหน่ง (เช่น บันทึก config) */
    public void global(Runnable task) {
        if (!plugin.isEnabled()) return;
        Bukkit.getGlobalRegionScheduler().execute(plugin, task);
    }

    /** รันบนเธรดที่เป็นเจ้าของ entity นี้ ถ้าอยู่บนเธรดนั้นแล้วจะรันทันที */
    public void entity(Entity entity, Runnable task) {
        if (!plugin.isEnabled() || entity == null) return;
        if (Bukkit.isOwnedByCurrentRegion(entity)) {
            task.run();
            return;
        }
        entity.getScheduler().run(plugin, t -> task.run(), null);
    }

    /** รันซ้ำบนเธรดของ entity (หยุดเองเมื่อ entity หายไป เช่น ผู้เล่นออกจากเกม) */
    public ScheduledTask entityTimer(Entity entity, Consumer<ScheduledTask> task, long delayTicks, long periodTicks) {
        return entity.getScheduler().runAtFixedRate(plugin, task, null, Math.max(1, delayTicks), Math.max(1, periodTicks));
    }

    public void async(Runnable task) {
        if (!plugin.isEnabled()) return;
        Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }

    public ScheduledTask asyncTimer(Runnable task, long delay, long period, TimeUnit unit) {
        return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> task.run(), delay, period, unit);
    }

    public void cancelAll() {
        Bukkit.getGlobalRegionScheduler().cancelTasks(plugin);
        Bukkit.getAsyncScheduler().cancelTasks(plugin);
    }

    private static boolean classExists(String name) {
        try {
            Class.forName(name);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }
}
