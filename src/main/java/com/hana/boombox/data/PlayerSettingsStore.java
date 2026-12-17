package com.hana.boombox.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Logger;

/**
 * เก็บค่าตั้งของผู้เล่นทุกคนใน players.yml
 * (ย้ายค่าระยะจาก userdata.yml รุ่นเก่ามาให้อัตโนมัติ)
 */
public class PlayerSettingsStore {

    private final File file;
    private final File legacyFile;
    private final Logger log;
    private final Map<UUID, PlayerSettings> settings = new ConcurrentHashMap<>();
    private final AtomicBoolean dirty = new AtomicBoolean(false);

    public PlayerSettingsStore(File dataFolder, Logger log) {
        this.file = new File(dataFolder, "players.yml");
        this.legacyFile = new File(dataFolder, "userdata.yml");
        this.log = log;
    }

    public PlayerSettings get(UUID uuid) {
        return settings.computeIfAbsent(uuid, u -> new PlayerSettings());
    }

    /** อ่านอย่างเดียว ไม่สร้างรายการใหม่ (ใช้ในจุดที่ถูกเรียกถี่ เช่น ตัวกรองเสียงต่อแพ็กเก็ต) */
    public PlayerSettings peek(UUID uuid) {
        return settings.get(uuid);
    }

    /** ค่าตั้งของทุกคน (ใช้ตรวจว่าใครปิดเสียงใคร) */
    public Map<UUID, PlayerSettings> all() {
        return settings;
    }

    public void markDirty() {
        dirty.set(true);
    }

    public void load() {
        settings.clear();
        if (file.exists()) {
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            for (String key : yml.getKeys(false)) {
                UUID uuid = parseUuid(key);
                ConfigurationSection sec = yml.getConfigurationSection(key);
                if (uuid == null || sec == null) continue;
                PlayerSettings s = get(uuid);
                if (sec.contains("radius")) s.setRadius((float) sec.getDouble("radius"));
                if (sec.contains("volume")) s.setVolume((float) sec.getDouble("volume"));
                s.setLanguage(sec.getString("language", null));
                s.setLyrics(sec.getBoolean("lyrics", true));
                s.setBossBar(sec.getBoolean("bossbar", true));
                s.setMuteAll(sec.getBoolean("mute-all", false));
                for (String m : sec.getStringList("muted")) {
                    UUID muted = parseUuid(m);
                    if (muted != null) s.getMutedOwners().add(muted);
                }
            }
        } else if (legacyFile.exists()) {
            YamlConfiguration legacy = YamlConfiguration.loadConfiguration(legacyFile);
            for (String key : legacy.getKeys(false)) {
                UUID uuid = parseUuid(key);
                if (uuid != null) get(uuid).setRadius((float) legacy.getDouble(key));
            }
            dirty.set(true);
            log.info("[Boombox] Migrated " + settings.size() + " entries from userdata.yml to players.yml");
        }
    }

    /** บันทึกเมื่อมีการเปลี่ยนแปลง (เรียกได้จากเธรดใดก็ได้) */
    public synchronized void saveIfDirty() {
        if (!dirty.getAndSet(false)) return;
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, PlayerSettings> e : settings.entrySet()) {
            PlayerSettings s = e.getValue();
            String k = e.getKey().toString();
            if (s.getRadius() != null) yml.set(k + ".radius", s.getRadius().doubleValue());
            if (s.getVolume() != null) yml.set(k + ".volume", s.getVolume().doubleValue());
            if (s.getLanguage() != null) yml.set(k + ".language", s.getLanguage());
            if (!s.isLyrics()) yml.set(k + ".lyrics", false);
            if (!s.isBossBar()) yml.set(k + ".bossbar", false);
            if (s.isMuteAll()) yml.set(k + ".mute-all", true);
            if (!s.getMutedOwners().isEmpty()) {
                List<String> muted = new ArrayList<>();
                for (UUID u : s.getMutedOwners()) muted.add(u.toString());
                yml.set(k + ".muted", muted);
            }
        }
        try {
            file.getParentFile().mkdirs();
            yml.save(file);
        } catch (Exception ex) {
            dirty.set(true);
            log.warning("[Boombox] Could not save players.yml: " + ex.getMessage());
        }
    }

    private static UUID parseUuid(String s) {
        try {
            return UUID.fromString(s);
        } catch (Exception e) {
            return null;
        }
    }
}
