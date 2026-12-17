package com.hana.boombox.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/** เพลย์ลิสต์ส่วนตัวของผู้เล่น เก็บแยกไฟล์ playlists/&lt;uuid&gt;.yml */
public class PlaylistStore {

    public static final Pattern NAME = Pattern.compile("[a-z0-9_-]{1,32}");

    public record Entry(String title, String uri) {}

    private final File folder;
    private final Logger log;

    public PlaylistStore(File dataFolder, Logger log) {
        this.folder = new File(dataFolder, "playlists");
        this.log = log;
    }

    public static String normalizeName(String name) {
        if (name == null) return null;
        String n = name.trim().toLowerCase(Locale.ROOT);
        return NAME.matcher(n).matches() ? n : null;
    }

    /** ชื่อเพลย์ลิสต์ → จำนวนเพลง */
    public synchronized Map<String, Integer> list(UUID owner) {
        Map<String, Integer> out = new LinkedHashMap<>();
        YamlConfiguration yml = load(owner);
        for (String key : yml.getKeys(false)) {
            out.put(key, yml.getMapList(key).size());
        }
        return out;
    }

    public synchronized List<Entry> get(UUID owner, String name) {
        YamlConfiguration yml = load(owner);
        if (!yml.contains(name)) return null;
        List<Entry> entries = new ArrayList<>();
        for (Map<?, ?> m : yml.getMapList(name)) {
            Object uri = m.get("uri");
            if (uri == null) continue;
            Object title = m.get("title");
            entries.add(new Entry(title != null ? title.toString() : uri.toString(), uri.toString()));
        }
        return entries;
    }

    public synchronized boolean save(UUID owner, String name, List<Entry> entries) {
        YamlConfiguration yml = load(owner);
        List<Map<String, String>> list = new ArrayList<>();
        for (Entry e : entries) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("title", e.title());
            m.put("uri", e.uri());
            list.add(m);
        }
        yml.set(name, list);
        return write(owner, yml);
    }

    public synchronized boolean delete(UUID owner, String name) {
        YamlConfiguration yml = load(owner);
        if (!yml.contains(name)) return false;
        yml.set(name, null);
        return write(owner, yml);
    }

    private File file(UUID owner) {
        return new File(folder, owner + ".yml");
    }

    private YamlConfiguration load(UUID owner) {
        File f = file(owner);
        return f.exists() ? YamlConfiguration.loadConfiguration(f) : new YamlConfiguration();
    }

    private boolean write(UUID owner, ConfigurationSection yml) {
        try {
            folder.mkdirs();
            ((YamlConfiguration) yml).save(file(owner));
            return true;
        } catch (Exception e) {
            log.warning("[Boombox] Could not save playlists for " + owner + ": " + e.getMessage());
            return false;
        }
    }
}
