package com.hana.boombox.i18n;

import com.hana.boombox.data.PlayerSettingsStore;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * ระบบข้อความหลายภาษา (ไทย / English / 日本語)
 *
 * <p>ข้อความอยู่ใน plugins/Boombox/lang/&lt;code&gt;.yml ในรูปแบบ MiniMessage
 * ภาษาของผู้เล่นเลือกตามลำดับ: ที่ผู้เล่นตั้งเอง → ภาษาของ client (ถ้าเปิด auto-detect) → ภาษาเริ่มต้นของเซิร์ฟเวอร์
 * key ที่ขาดในไฟล์ของแอดมินจะใช้ค่าจากไฟล์ในปลั๊กอินแทนเสมอ
 */
public class Lang {

    public static final List<String> SUPPORTED = List.of("th", "en", "ja");

    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final JavaPlugin plugin;
    private final PlayerSettingsStore settings;
    private final Map<String, YamlConfiguration> files = new HashMap<>();
    private String defaultLanguage = "th";
    private boolean detectClientLocale = true;

    public Lang(JavaPlugin plugin, PlayerSettingsStore settings) {
        this.plugin = plugin;
        this.settings = settings;
    }

    public void load(String defaultLanguage, boolean detectClientLocale) {
        this.defaultLanguage = normalize(defaultLanguage) != null ? normalize(defaultLanguage) : "en";
        this.detectClientLocale = detectClientLocale;
        files.clear();
        for (String code : SUPPORTED) {
            String path = "lang/" + code + ".yml";
            File file = new File(plugin.getDataFolder(), path);
            if (!file.exists()) {
                plugin.saveResource(path, false);
            }
            YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
            try (InputStream in = plugin.getResource(path)) {
                if (in != null) {
                    yml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
                }
            } catch (Exception e) {
                plugin.getLogger().warning("[Boombox] Could not read built-in " + path + ": " + e.getMessage());
            }
            files.put(code, yml);
        }
    }

    public String getDefaultLanguage() {
        return defaultLanguage;
    }

    /** ภาษาที่ใช้กับผู้รับข้อความนี้ */
    public String languageOf(CommandSender sender) {
        if (sender instanceof Player player) {
            String chosen = normalize(settings.get(player.getUniqueId()).getLanguage());
            if (chosen != null) return chosen;
            if (detectClientLocale) {
                Locale locale = player.locale();
                String client = locale == null ? null : normalize(locale.getLanguage());
                if (client != null) return client;
            }
        }
        return defaultLanguage;
    }

    /** "th", "th_TH", "ja-JP", "english" → รหัสภาษาที่รองรับ หรือ null */
    public static String normalize(String value) {
        if (value == null || value.isBlank()) return null;
        String v = value.trim().toLowerCase(Locale.ROOT);
        if (v.startsWith("th") || v.equals("thai") || v.equals("ไทย")) return "th";
        if (v.startsWith("ja") || v.startsWith("jp") || v.equals("japanese") || v.equals("日本語")) return "ja";
        if (v.startsWith("en") || v.equals("english")) return "en";
        return null;
    }

    // ---------- ข้อความ ----------

    /** ข้อความดิบ (MiniMessage) ของ key นี้ในภาษาของผู้รับ */
    public String rawString(CommandSender to, String key) {
        String lang = languageOf(to);
        String value = string(lang, key);
        if (value == null && !lang.equals(defaultLanguage)) value = string(defaultLanguage, key);
        if (value == null && !lang.equals("en")) value = string("en", key);
        return value != null ? value : key;
    }

    private String string(String lang, String key) {
        YamlConfiguration yml = files.get(lang);
        if (yml == null) return null;
        if (yml.isList(key)) return String.join("\n", yml.getStringList(key));
        return yml.getString(key);
    }

    /** ข้อความไม่มี prefix */
    public Component get(CommandSender to, String key, TagResolver... placeholders) {
        return MM.deserialize(rawString(to, key), placeholders);
    }

    /** รายการข้อความ (หนึ่ง Component ต่อบรรทัด) */
    public List<Component> lines(CommandSender to, String key, TagResolver... placeholders) {
        List<Component> out = new ArrayList<>();
        for (String line : rawString(to, key).split("\n", -1)) {
            out.add(MM.deserialize(line, placeholders));
        }
        return out;
    }

    /** ส่งข้อความพร้อม prefix */
    public void send(CommandSender to, String key, TagResolver... placeholders) {
        if (to == null) return;
        to.sendMessage(prefix(to).append(get(to, key, placeholders)));
    }

    /** ส่งข้อความหลายบรรทัด ไม่มี prefix (เช่น หน้า help) */
    public void sendLines(CommandSender to, String key, TagResolver... placeholders) {
        if (to == null) return;
        for (Component line : lines(to, key, placeholders)) {
            to.sendMessage(line);
        }
    }

    public Component prefix(CommandSender to) {
        return get(to, "prefix");
    }

    // ---------- placeholder ----------

    /** ค่าจากผู้ใช้/ภายนอก (เช่น ชื่อเพลง) ใส่แบบไม่แปลความ กัน MiniMessage injection */
    public static TagResolver p(String name, Object value) {
        return Placeholder.unparsed(name, String.valueOf(value));
    }

    /** ใส่ Component สำเร็จรูป (เช่น ข้อความที่แปลแล้วอีกอัน) */
    public static TagResolver c(String name, Component value) {
        return Placeholder.component(name, value);
    }

    public static String plain(Component component) {
        return net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer.plainText().serialize(component);
    }
}
