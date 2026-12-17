package com.hana.boombox.audio.resolvers;

import com.sedmelluq.discord.lavaplayer.source.soundcloud.*;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpClientTools;
import com.sedmelluq.discord.lavaplayer.tools.io.HttpInterface;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.util.EntityUtils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class ResilientSoundCloudFormatHandler implements SoundCloudFormatHandler {

    private static final String PREFIX_OPUS = "O:";
    private static final String PREFIX_MP3_HLS = "U:";
    private static final String PREFIX_AAC_HLS = "A:";
    private static final String PREFIX_PROGRESSIVE = "M:";
    private static final Pattern MAP_PATTERN = Pattern.compile("#EXT-X-MAP:URI=\"([^\"]+)\"");

    private final java.util.Map<String, byte[]> initCache = new java.util.concurrent.ConcurrentHashMap<>();
    private SoundCloudAudioSourceManager sourceManager;

    public void setSourceManager(SoundCloudAudioSourceManager sourceManager) {
        this.sourceManager = sourceManager;
    }

    @Override
    public SoundCloudTrackFormat chooseBestFormat(List<SoundCloudTrackFormat> formats) {
        if (formats == null || formats.isEmpty()) {
            throw new RuntimeException("No SoundCloud formats available");
        }

        // 1. Try Opus HLS
        for (SoundCloudTrackFormat format : formats) {
            String proto = format.getProtocol();
            String mime = format.getMimeType();
            if (isHls(proto) && isOpus(mime)) {
                return format;
            }
        }

        // 2. Try Progressive MP3 (fastest & most reliable when available)
        for (SoundCloudTrackFormat format : formats) {
            String proto = format.getProtocol();
            String mime = format.getMimeType();
            if (isProgressive(proto) && isMp3(mime)) {
                return format;
            }
        }

        // 3. Try MP3 HLS
        for (SoundCloudTrackFormat format : formats) {
            String proto = format.getProtocol();
            String mime = format.getMimeType();
            if (isHls(proto) && isMp3(mime)) {
                return format;
            }
        }

        // 4. Try AAC HLS (audio/mp4; codecs="mp4a.40.2" - standard modern SoundCloud format)
        for (SoundCloudTrackFormat format : formats) {
            String proto = format.getProtocol();
            String mime = format.getMimeType();
            if (isHls(proto) && isAac(mime)) {
                return format;
            }
        }

        // 5. Any HLS format that is NOT broken audio/mpegurl (which returns 404)
        for (SoundCloudTrackFormat format : formats) {
            if (isHls(format.getProtocol()) && !isBrokenMpegUrl(format.getMimeType())) {
                return format;
            }
        }

        // 6. Fallback to first available format
        return formats.get(0);
    }

    @Override
    public String buildFormatIdentifier(SoundCloudTrackFormat format) {
        String proto = format.getProtocol();
        String mime = format.getMimeType();
        String lookupUrl = format.getLookupUrl();

        if (isHls(proto) && isOpus(mime)) {
            return PREFIX_OPUS + lookupUrl;
        } else if (isHls(proto) && isMp3(mime)) {
            return PREFIX_MP3_HLS + lookupUrl;
        } else if (isHls(proto) && isAac(mime)) {
            return PREFIX_AAC_HLS + lookupUrl;
        } else if (isProgressive(proto)) {
            return PREFIX_PROGRESSIVE + lookupUrl;
        } else {
            if (isHls(proto)) {
                return PREFIX_AAC_HLS + lookupUrl;
            }
            return PREFIX_PROGRESSIVE + lookupUrl;
        }
    }

    @Override
    public SoundCloudM3uInfo getM3uInfo(String identifier) {
        if (identifier.startsWith(PREFIX_OPUS)) {
            return new SoundCloudM3uInfo(identifier.substring(PREFIX_OPUS.length()), SoundCloudOpusSegmentDecoder::new);
        } else if (identifier.startsWith(PREFIX_MP3_HLS)) {
            return new SoundCloudM3uInfo(identifier.substring(PREFIX_MP3_HLS.length()), SoundCloudMp3SegmentDecoder::new);
        } else if (identifier.startsWith(PREFIX_AAC_HLS)) {
            String lookupUrl = identifier.substring(PREFIX_AAC_HLS.length());
            byte[] initBytes = fetchInitBytes(lookupUrl);
            return new SoundCloudM3uInfo(lookupUrl, streamSupplier -> new SoundCloudAacSegmentDecoder(streamSupplier, initBytes));
        }
        return null;
    }

    @Override
    public String getMp3LookupUrl(String identifier) {
        if (identifier.startsWith(PREFIX_PROGRESSIVE)) {
            return identifier.substring(PREFIX_PROGRESSIVE.length());
        }
        return null;
    }

    private byte[] fetchInitBytes(String lookupUrl) {
        if (initCache.containsKey(lookupUrl)) {
            return initCache.get(lookupUrl);
        }

        if (sourceManager == null) {
            return null;
        }

        try (HttpInterface http = sourceManager.getHttpInterface()) {
            // 1. Get presigned m3u8 playlist URL from SoundCloud API
            String playlistUrl = SoundCloudHelper.loadPlaybackUrl(http, lookupUrl);
            if (playlistUrl == null) {
                return null;
            }

            // 2. Fetch the m3u8 playlist text
            String m3u8Content;
            try (CloseableHttpResponse response = http.execute(new HttpGet(playlistUrl))) {
                int statusCode = response.getStatusLine().getStatusCode();
                if (!HttpClientTools.isSuccessWithContent(statusCode)) {
                    return null;
                }
                m3u8Content = EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
            }

            // 3. Extract the presigned init.mp4 URL from #EXT-X-MAP:URI="..."
            Matcher matcher = MAP_PATTERN.matcher(m3u8Content);
            String initUrl = null;
            if (matcher.find()) {
                initUrl = matcher.group(1);
            } else {
                initUrl = playlistUrl.replace("playlist.m3u8", "init.mp4");
            }

            // 4. Download init.mp4 bytes (contains ftyp + moov header boxes, typically ~1KB)
            try (CloseableHttpResponse response = http.execute(new HttpGet(initUrl))) {
                int statusCode = response.getStatusLine().getStatusCode();
                if (HttpClientTools.isSuccessWithContent(statusCode)) {
                    byte[] bytes = EntityUtils.toByteArray(response.getEntity());
                    initCache.put(lookupUrl, bytes);
                    return bytes;
                }
            }
        } catch (Throwable t) {
            // Graceful fallback: return null if init.mp4 could not be fetched
        }
        return null;
    }

    private boolean isHls(String protocol) {
        return "hls".equalsIgnoreCase(protocol);
    }

    private boolean isProgressive(String protocol) {
        return "progressive".equalsIgnoreCase(protocol);
    }

    private boolean isOpus(String mime) {
        if (mime == null) return false;
        String lower = mime.toLowerCase();
        return lower.contains("ogg") || lower.contains("opus");
    }

    private boolean isMp3(String mime) {
        if (mime == null) return false;
        String lower = mime.toLowerCase();
        if (lower.contains("mpegurl")) return false;
        return lower.equals("audio/mpeg") || lower.equals("audio/mp3");
    }

    private boolean isAac(String mime) {
        if (mime == null) return false;
        String lower = mime.toLowerCase();
        return lower.startsWith("audio/mp4") || lower.contains("mp4a") ||
               lower.contains("aac") || lower.contains("m4a");
    }

    private boolean isBrokenMpegUrl(String mime) {
        if (mime == null) return false;
        return mime.toLowerCase().contains("mpegurl");
    }
}
