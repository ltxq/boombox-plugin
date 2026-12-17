package com.hana.boombox.i18n;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/** ไฟล์ภาษาทั้ง 3 ต้องมี key ครบเท่ากัน และใช้ placeholder ชุดเดียวกัน */
class LangFilesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("<([a-z][a-z0-9_-]*)>");
    private static final Set<String> STYLE_TAGS = Set.of(
            "red", "green", "gray", "dark_gray", "white", "yellow", "gold", "aqua", "light_purple",
            "bold", "underlined", "reset", "italic");

    private static YamlConfiguration load(String code) {
        var in = LangFilesTest.class.getClassLoader().getResourceAsStream("lang/" + code + ".yml");
        assertNotNull(in, "missing lang/" + code + ".yml");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    private static Set<String> leafKeys(YamlConfiguration yml) {
        Set<String> keys = new TreeSet<>();
        for (String k : yml.getKeys(true)) {
            if (!yml.isConfigurationSection(k)) keys.add(k);
        }
        return keys;
    }

    private static Set<String> placeholders(YamlConfiguration yml, String key) {
        String value = yml.isList(key) ? String.join("\n", yml.getStringList(key)) : yml.getString(key, "");
        Set<String> out = new TreeSet<>();
        Matcher m = PLACEHOLDER.matcher(value);
        while (m.find()) {
            if (!STYLE_TAGS.contains(m.group(1))) out.add(m.group(1));
        }
        return out;
    }

    @Test
    void allLanguagesHaveTheSameKeysAndPlaceholders() {
        YamlConfiguration th = load("th");
        Set<String> reference = leafKeys(th);
        assertTrue(reference.size() > 100, "unexpectedly few keys: " + reference.size());
        for (String code : Lang.SUPPORTED) {
            YamlConfiguration other = load(code);
            assertEquals(reference, leafKeys(other), "key mismatch in " + code + ".yml");
            for (String key : reference) {
                assertEquals(placeholders(th, key), placeholders(other, key),
                        "placeholder mismatch for '" + key + "' in " + code + ".yml");
            }
        }
    }

    @Test
    void normalizeAcceptsCommonForms() {
        assertEquals("th", Lang.normalize("th_TH"));
        assertEquals("ja", Lang.normalize("ja-JP"));
        assertEquals("ja", Lang.normalize("日本語"));
        assertEquals("en", Lang.normalize("en_us"));
        assertEquals("th", Lang.normalize("ไทย"));
        assertNull(Lang.normalize("de_DE"));
        assertNull(Lang.normalize(""));
        assertNull(Lang.normalize(null));
    }
}
