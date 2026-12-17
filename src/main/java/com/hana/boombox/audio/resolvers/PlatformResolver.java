package com.hana.boombox.audio.resolvers;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class PlatformResolver {

    private static final Pattern DEEZER_TRACK_PATTERN = Pattern.compile("deezer\\.com/(?:[a-z]{2}/)?track/(\\d+)");
    private static final Pattern BILIBILI_BV_PATTERN = Pattern.compile("(BV[a-zA-Z0-9]{10})");
    private static final Pattern NICONICO_PATTERN = Pattern.compile("nicovideo\\.jp/watch/(sm\\d+)");
    private static final Pattern SPOTIFY_TRACK_PATTERN = Pattern.compile("(?:open\\.spotify\\.com/(?:[a-z]{2}/)?track/|spotify:track:)([a-zA-Z0-9]+)");

    private static final Map<String, String> SHORT_LINK_CACHE = new ConcurrentHashMap<>();
    private static final Map<String, String> QUERY_CACHE = new ConcurrentHashMap<>();

    public enum PlatformType {
        APPLE_MUSIC,
        BANDCAMP,
        DEEZER,
        BILIBILI,
        NICONICO,
        SPOTIFY,
        SOUNDCLOUD,
        STANDARD
    }

    public static boolean isShortLink(String url) {
        if (url == null) return false;
        String lower = url.toLowerCase();
        return lower.contains("on.soundcloud.com")
                || lower.contains("soundcloud.app.goo.gl")
                || lower.contains("deezer.page.link")
                || lower.contains("spotify.link")
                || lower.contains("b23.tv");
    }

    /**
     * ขยายลิงก์ย่อ (Short Link) เช่น on.soundcloud.com ให้เป็น URL ตัวเต็มอย่างรวดเร็ว (พร้อม Cache)
     */
    public static String unshortenUrl(String shortUrl) {
        if (shortUrl == null) return null;
        if (SHORT_LINK_CACHE.containsKey(shortUrl)) {
            return SHORT_LINK_CACHE.get(shortUrl);
        }

        String currentUrl = shortUrl;
        int maxRedirects = 5;
        for (int i = 0; i < maxRedirects; i++) {
            HttpURLConnection conn = null;
            try {
                URL url = URI.create(currentUrl).toURL();
                conn = (HttpURLConnection) url.openConnection();
                conn.setInstanceFollowRedirects(false);
                // Use HEAD request first for lightning-fast header resolution without downloading body
                conn.setRequestMethod("HEAD");
                conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
                conn.setRequestProperty("Accept", "*/*");
                conn.setConnectTimeout(3000);
                conn.setReadTimeout(3000);

                int status = conn.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = conn.getHeaderField("Location");
                    if (location != null && !location.isEmpty()) {
                        if (location.startsWith("/")) {
                            URI base = URI.create(currentUrl);
                            currentUrl = base.getScheme() + "://" + base.getHost() + location;
                        } else {
                            currentUrl = location;
                        }
                        continue;
                    }
                } else if (status == 200 || status == 405) {
                    // Fallback to fast GET if HEAD didn't redirect or method not allowed
                    conn.disconnect();
                    conn = (HttpURLConnection) URI.create(currentUrl).toURL().openConnection();
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36");
                    conn.setConnectTimeout(3000);
                    conn.setReadTimeout(3000);

                    int getStatus = conn.getResponseCode();
                    if (getStatus >= 300 && getStatus < 400) {
                        String loc = conn.getHeaderField("Location");
                        if (loc != null && !loc.isEmpty()) {
                            currentUrl = loc;
                            continue;
                        }
                    }

                    try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                        String line;
                        int linesRead = 0;
                        while ((line = reader.readLine()) != null && linesRead++ < 60) {
                            Matcher m = Pattern.compile("(?i)<meta\\s+(?:property|name)=[\"'](?:og:url|twitter:url)[\"']\\s+content=[\"'](https?://[^\"']+)[\"']").matcher(line);
                            if (m.find()) {
                                currentUrl = m.group(1);
                                break;
                            }
                            Matcher m2 = Pattern.compile("(?i)<link\\s+rel=[\"']canonical[\"']\\s+href=[\"'](https?://[^\"']+)[\"']").matcher(line);
                            if (m2.find()) {
                                currentUrl = m2.group(1);
                                break;
                            }
                        }
                    }
                }
                break;
            } catch (Exception e) {
                break;
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }

        SHORT_LINK_CACHE.put(shortUrl, currentUrl);
        return currentUrl;
    }

    public static PlatformType detectPlatform(String url) {
        if (url == null) return PlatformType.STANDARD;
        String lower = url.toLowerCase();
        if (lower.contains("soundcloud.com") || lower.contains("on.soundcloud.com") || lower.contains("soundcloud.app.goo.gl")) return PlatformType.SOUNDCLOUD;
        if (lower.contains("music.apple.com")) return PlatformType.APPLE_MUSIC;
        if (lower.contains("bandcamp.com")) return PlatformType.BANDCAMP;
        if (lower.contains("deezer.com") || lower.contains("deezer.page.link")) return PlatformType.DEEZER;
        if (lower.contains("bilibili.com") || lower.contains("b23.tv")) return PlatformType.BILIBILI;
        if (lower.contains("nicovideo.jp")) return PlatformType.NICONICO;
        if (lower.contains("spotify.com") || lower.startsWith("spotify:") || lower.contains("spotify.link")) return PlatformType.SPOTIFY;
        return PlatformType.STANDARD;
    }

    /**
     * ดึงชื่อเพลงและแปลงเป็น Search Query สำหรับแพลตฟอร์มต่างๆ (พร้อมระบบ Cache ค้นหาเพลงเดิมแบบ 0ms)
     */
    public static String resolveSearchQuery(String rawUrl) {
        if (rawUrl == null) return null;
        if (QUERY_CACHE.containsKey(rawUrl)) {
            return QUERY_CACHE.get(rawUrl);
        }

        String targetUrl = rawUrl;
        if (isShortLink(targetUrl)) {
            String expanded = unshortenUrl(targetUrl);
            if (expanded != null && !expanded.isEmpty()) {
                targetUrl = expanded;
            }
        }

        PlatformType type = detectPlatform(targetUrl);
        String result;
        switch (type) {
            case APPLE_MUSIC:
                result = resolveAppleMusic(targetUrl);
                break;
            case DEEZER:
                result = resolveDeezer(targetUrl);
                break;
            case BILIBILI:
                result = resolveBilibili(targetUrl);
                break;
            case NICONICO:
                result = resolveNicoNico(targetUrl);
                break;
            case SPOTIFY:
                result = resolveSpotify(targetUrl);
                break;
            case SOUNDCLOUD:
            case BANDCAMP:
            case STANDARD:
            default:
                result = targetUrl;
                break;
        }

        if (result != null) {
            QUERY_CACHE.put(rawUrl, result);
        }
        return result;
    }

    // --- 4. Apple Music Resolver ---
    public static String resolveAppleMusic(String appleMusicUrl) {
        try {
            String endpoint = "https://music.apple.com/oembed?url=" + URLEncoder.encode(appleMusicUrl, StandardCharsets.UTF_8);
            JsonObject json = fetchJson(endpoint);
            if (json != null) {
                String title = json.has("title") ? json.get("title").getAsString() : "";
                String author = json.has("author_name") ? json.get("author_name").getAsString() : "";
                if (!title.isEmpty()) {
                    return "scsearch:" + cleanTitle(title) + (author.isEmpty() ? "" : " " + author);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    // --- 5. Deezer Resolver ---
    public static String resolveDeezer(String deezerUrl) {
        try {
            Matcher matcher = DEEZER_TRACK_PATTERN.matcher(deezerUrl);
            if (matcher.find()) {
                String trackId = matcher.group(1);
                String apiUrl = "https://api.deezer.com/track/" + trackId;
                JsonObject json = fetchJson(apiUrl);
                if (json != null && json.has("title")) {
                    String title = json.get("title").getAsString();
                    String artist = json.has("artist") ? json.getAsJsonObject("artist").get("name").getAsString() : "";
                    return "scsearch:" + cleanTitle(title) + (artist.isEmpty() ? "" : " " + artist);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    // --- 6. Bilibili Resolver ---
    public static String resolveBilibili(String bilibiliUrl) {
        try {
            Matcher matcher = BILIBILI_BV_PATTERN.matcher(bilibiliUrl);
            if (matcher.find()) {
                String bvid = matcher.group(1);
                String apiUrl = "https://api.bilibili.com/x/web-interface/view?bvid=" + bvid;
                JsonObject json = fetchJson(apiUrl);
                if (json != null && json.has("code") && json.get("code").getAsInt() == 0) {
                    JsonObject data = json.getAsJsonObject("data");
                    String title = data.get("title").getAsString();
                    String owner = data.has("owner") ? data.getAsJsonObject("owner").get("name").getAsString() : "";
                    return "ytsearch:" + cleanTitle(title) + (owner.isEmpty() ? "" : " " + owner);
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    // --- 6. NicoNico Resolver ---
    public static String resolveNicoNico(String nicoUrl) {
        try {
            String endpoint = "https://embed.nicovideo.jp/oembed?url=" + URLEncoder.encode(nicoUrl, StandardCharsets.UTF_8);
            JsonObject json = fetchJson(endpoint);
            if (json != null && json.has("title")) {
                String title = json.get("title").getAsString();
                String author = json.has("author_name") ? json.get("author_name").getAsString() : "";
                return "ytsearch:" + cleanTitle(title) + (author.isEmpty() ? "" : " " + author);
            }
        } catch (Exception ignored) {}
        return null;
    }

    // --- Spotify: ดึงชื่อเพลง + ศิลปินจาก embed (ไม่ต้องใช้ API key) ---
    public static String resolveSpotify(String spotifyUrl) {
        try {
            Matcher matcher = SPOTIFY_TRACK_PATTERN.matcher(spotifyUrl);
            if (matcher.find()) {
                String id = matcher.group(1);
                String html = fetchText("https://open.spotify.com/embed/track/" + id);
                if (html != null) {
                    Matcher title = Pattern.compile("<title>([^<]+)</title>").matcher(html);
                    if (title.find()) {
                        String text = title.group(1).replace("| Spotify", "").trim();
                        if (!text.isEmpty()) {
                            return "scsearch:" + cleanTitle(text);
                        }
                    }
                }

                JsonObject json = fetchJson("https://open.spotify.com/oembed?url="
                        + URLEncoder.encode(spotifyUrl, StandardCharsets.UTF_8));
                if (json != null && json.has("title")) {
                    return "scsearch:" + cleanTitle(json.get("title").getAsString());
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    // --- 7. YouTube oEmbed Quick Title Resolver (Fast & Never Blocked by Datacenters) ---
    public static String fetchYoutubeOembedTitle(String youtubeUrl) {
        try {
            String endpoint = "https://www.youtube.com/oembed?url=" + URLEncoder.encode(youtubeUrl, StandardCharsets.UTF_8) + "&format=json";
            JsonObject json = fetchJson(endpoint);
            if (json != null && json.has("title")) {
                return json.get("title").getAsString();
            }
        } catch (Exception ignored) {}
        return fetchOembedTitle(youtubeUrl);
    }

    /** ดึงชื่อเพลงจากลิงก์ทั่วไปผ่าน noembed (ใช้ตอนแพลตฟอร์มต้นทางโหลดไม่ได้) */
    public static String fetchOembedTitle(String url) {
        try {
            String endpoint = "https://noembed.com/embed?url=" + URLEncoder.encode(url, StandardCharsets.UTF_8);
            JsonObject json = fetchJson(endpoint);
            if (json != null && json.has("title")) {
                return json.get("title").getAsString();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String fetchText(String urlString) {
        try {
            URL url = URI.create(urlString).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) HanaBoombox/1.0");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            if (conn.getResponseCode() == 200) {
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null && sb.length() < 20000) {
                        sb.append(line).append('\n');
                    }
                }
                return sb.toString();
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static JsonObject fetchJson(String urlString) {
        try {
            URL url = URI.create(urlString).toURL();
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) HanaBoombox/1.0");
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);

            if (conn.getResponseCode() == 200) {
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    return JsonParser.parseReader(reader).getAsJsonObject();
                }
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String cleanTitle(String title) {
        // Remove special markup or extra parentheses if necessary
        return title.replaceAll("[\\[\\]()#]", " ").trim();
    }
}
