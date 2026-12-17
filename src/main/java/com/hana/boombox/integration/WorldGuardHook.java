package com.hana.boombox.integration;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flag;
import com.sk89q.worldguard.protection.flags.StateFlag;
import com.sk89q.worldguard.protection.flags.registry.FlagConflictException;
import com.sk89q.worldguard.protection.flags.registry.FlagRegistry;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.logging.Logger;

/**
 * flag "boombox" ของ WorldGuard (ค่าเริ่มต้น allow) ตั้ง deny ใน region เพื่อห้ามเปิดเพลง
 * คลาสนี้ถูกโหลดเฉพาะเมื่อมี WorldGuard เท่านั้น
 */
final class WorldGuardHook {

    static final String FLAG_NAME = "boombox";

    private final StateFlag flag;

    private WorldGuardHook(StateFlag flag) {
        this.flag = flag;
    }

    static WorldGuardHook register(Logger log) {
        FlagRegistry registry = WorldGuard.getInstance().getFlagRegistry();
        StateFlag flag;
        try {
            flag = new StateFlag(FLAG_NAME, true);
            registry.register(flag);
        } catch (FlagConflictException | IllegalStateException e) {
            Flag<?> existing = registry.get(FLAG_NAME);
            if (!(existing instanceof StateFlag state)) {
                throw new IllegalStateException("Flag '" + FLAG_NAME + "' is already registered by another plugin");
            }
            flag = state;
        }
        log.info("[Boombox] WorldGuard flag '" + FLAG_NAME + "' registered");
        return new WorldGuardHook(flag);
    }

    boolean allows(Player player, Location location) {
        var query = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        return query.testState(BukkitAdapter.adapt(location), WorldGuardPlugin.inst().wrapPlayer(player), flag);
    }
}
