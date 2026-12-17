package com.hana.boombox.lyrics;

import com.grack.nanojson.JsonArray;
import com.grack.nanojson.JsonObject;
import com.grack.nanojson.JsonParser;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.logging.Logger;
import java.util.regex.Pattern;

/**
 * ดึงเนื้อเพลงแบบซิงก์เวลาจาก LRCLIB (https://lrclib.net ฟรี ไม่ต้องใช้ API key)
 * ผลลัพธ์ถูกแคชไว้ (รวมกรณีไม่พบ) เพื่อไม่ยิงซ้ำ
 */
public class LyricsService {

    private static final String API = "https://lrclib.net/api/";
    private static final int CACHE_SIZE = 256;
    private static final Pattern NOISE = Pattern.compile(
            "(?i)\\s*[(\\[【「]?\\s*(official\\s*(music\\s*)?(video|audio|mv|lyric(s)?\\s*video)|lyrics?(\\s*video)?|mv|m/v|pv|hd|hq|4k|audio|visuali[sz]er|full\\s*ver(sion|\\.)?)\\s*[)\\]】」]?");
    private static final Pattern BRACKETS = Pattern.compile("\\s*[(\\[【][^)\\]】]*[)\\]】]");

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final String userAgent;
    private final Logger log;
    private final Map<String, List<LyricLine>> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(64, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, List<LyricLine>> eldest) {
                    return size() > CACHE_SIZE;
                }
            });
    private volatile boolean enabled = true;

    public LyricsService(String version, Logger log) {
        this.userAgent = "HanaBoombox/" + version;
        this.log = log;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** เนื้อเพลงของ track นี้ (รายการว่างถ้าไม่พบหรือไม่มีเวลากำกับ) ไม่ throw */
    public CompletableFuture<List<LyricLine>> fetch(AudioTrack track) {
        if (!enabled || track == null || track.getInfo().isStream) {
            return CompletableFuture.completedFuture(List.of());
        }
        String[] parsed = guessArtistAndTitle(track.getInfo().author, track.getInfo().title);
        String artist = parsed[0];
        String title = parsed[1];
        long seconds = track.getDuration() / 1000;
        String key = (artist + "|" + title).toLowerCase();
        List<LyricLine> cached = cache.get(key);
        if (cached != null) return CompletableFuture.completedFuture(cached);

        return CompletableFuture.supplyAsync(() -> {
            List<LyricLine> lines = List.of();
            try {
                lines = getExact(artist, title, seconds);
                if (lines.isEmpty()) lines = search(artist + " " + title, seconds);
            } catch (Exception e) {
                log.fine("[Boombox] Lyrics lookup failed for " + title + ": " + e.getMessage());
            }
            cache.put(key, lines);
            return lines;
        });
    }

    private List<LyricLine> getExact(String artist, String title, long seconds) throws Exception {
        if (artist.isBlank()) return List.of();
        String url = API + "get?track_name=" + enc(title) + "&artist_name=" + enc(artist)
                + (seconds > 0 ? "&duration=" + seconds : "");
        String body = get(url);
        if (body == null) return List.of();
        JsonObject obj = JsonParser.object().from(body);
        return LyricLine.parseLrc(obj.getString("syncedLyrics", null));
    }

    private List<LyricLine> search(String query, long seconds) throws Exception {
        String body = get(API + "search?q=" + enc(query.trim()));
        if (body == null) return List.of();
        JsonArray arr = JsonParser.array().from(body);
        JsonObject best = null;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < arr.size(); i++) {
            JsonObject o = arr.getObject(i);
            if (o == null || o.getString("syncedLyrics", null) == null) continue;
            long diff = seconds > 0 ? Math.abs((long) o.getDouble("duration", 0) - seconds) : 0;
            if (diff < bestDiff) {
                best = o;
                bestDiff = diff;
            }
        }
        // ยอมรับเฉพาะผลที่ความยาวต่างกันไม่เกิน 10 วินาที กันเนื้อเพลงผิดเพลง
        if (best == null || (seconds > 0 && bestDiff > 10)) return List.of();
        return LyricLine.parseLrc(best.getString("syncedLyrics", null));
    }

    private String get(String url) throws Exception {
        HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", userAgent)
                .GET().build();
        HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        return res.statusCode() == 200 ? res.body() : null;
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    /**
     * แยกศิลปินกับชื่อเพลงจากข้อมูลของแหล่งเพลง
     * เช่น author "RickAstleyVEVO", title "Rick Astley - Never Gonna Give You Up (Official Video)"
     * → ["Rick Astley", "Never Gonna Give You Up"]
     */
    public static String[] guessArtistAndTitle(String author, String title) {
        String t = title == null ? "" : BRACKETS.matcher(title).replaceAll(" ");
        t = NOISE.matcher(t).replaceAll(" ").replaceAll("\\s+", " ").trim();
        String a = author == null ? "" : author
                .replaceAll("(?i)\\s*-\\s*topic$", "")
                .replaceAll("(?i)vevo$", "")
                .replaceAll("(?i)\\s*official$", "")
                .trim();
        int dash = indexOfSeparator(t);
        if (dash > 0) {
            a = t.substring(0, dash).trim();
            t = t.substring(dash).replaceFirst("^\\s*[-–—|/]\\s*", "").trim();
        }
        t = t.replaceAll("(?i)\\s+(ft|feat)\\.?\\s.*$", "").trim();
        return new String[]{a, t};
    }

    private static int indexOfSeparator(String t) {
        for (String sep : new String[]{" - ", " – ", " — ", " | "}) {
            int i = t.indexOf(sep);
            if (i > 0) return i;
        }
        return -1;
    }
}
