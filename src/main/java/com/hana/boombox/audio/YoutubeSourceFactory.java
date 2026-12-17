package com.hana.boombox.audio;

import com.hana.boombox.config.BoomboxConfig;
import dev.lavalink.youtube.YoutubeAudioSourceManager;
import dev.lavalink.youtube.YoutubeSourceOptions;
import dev.lavalink.youtube.cipher.ResilientYoutubeCipherManager;
import dev.lavalink.youtube.clients.AndroidVr;
import dev.lavalink.youtube.clients.Ios;
import dev.lavalink.youtube.clients.MWeb;
import dev.lavalink.youtube.clients.Music;
import dev.lavalink.youtube.clients.Tv;
import dev.lavalink.youtube.clients.TvHtml5Simply;
import dev.lavalink.youtube.clients.Web;
import dev.lavalink.youtube.clients.WebEmbedded;
import dev.lavalink.youtube.clients.skeleton.Client;
import org.apache.http.HttpHost;
import org.apache.http.auth.AuthScope;
import org.apache.http.auth.UsernamePasswordCredentials;
import org.apache.http.impl.client.BasicCredentialsProvider;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

/**
 * สร้าง YouTube source manager ตามการตั้งค่าใน config.yml
 *
 * <p>YouTube บล็อก IP ของ datacenter/โฮสต์เช่า ("Sign in to confirm you're not a bot" / "requires login")
 * วิธีที่ได้ผลจริงมี 3 ทาง ใช้ร่วมกันได้:
 * <ol>
 *   <li>OAuth (บัญชี Google สำรอง) → ใช้กับ client ตระกูล TV</li>
 *   <li>poToken + visitorData → ใช้กับ client ตระกูล WEB</li>
 *   <li>proxy (residential) → เปลี่ยน IP ที่ YouTube เห็น</li>
 * </ol>
 * และ remote cipher (yt-cipher) สำหรับถอดรหัสลายเซ็นเมื่อ YouTube เปลี่ยน player script
 */
public final class YoutubeSourceFactory {

    private YoutubeSourceFactory() {}

    public static YoutubeAudioSourceManager create(BoomboxConfig cfg, Logger log) {
        // poToken ต้องตั้งก่อนสร้าง client
        String poToken = cfg.getYoutubePoToken();
        String visitorData = cfg.getYoutubeVisitorData();
        boolean hasPoToken = !poToken.isEmpty() && !visitorData.isEmpty();
        if (hasPoToken) {
            Web.setPoTokenAndVisitorData(poToken, visitorData);
            log.info("[Boombox] YouTube poToken + visitorData configured for WEB clients.");
        } else if (!poToken.isEmpty() || !visitorData.isEmpty()) {
            log.warning("[Boombox] youtube.po-token and youtube.visitor-data must be set together - ignoring.");
        }

        YoutubeSourceOptions options = new YoutubeSourceOptions()
                .setAllowSearch(true)
                .setAllowDirectVideoIds(true)
                .setAllowDirectPlaylistIds(true);

        String cipherUrl = cfg.getYoutubeRemoteCipherUrl();
        boolean remoteCipher = !cipherUrl.isEmpty();
        if (remoteCipher) {
            options.setRemoteCipher(cipherUrl, emptyToNull(cfg.getYoutubeRemoteCipherPassword()), "HanaBoombox");
            log.info("[Boombox] YouTube remote cipher server: " + cipherUrl);
        }

        YoutubeAudioSourceManager source = new YoutubeAudioSourceManager(options,
                buildClients(cfg.isYoutubeOauthEnabled(), hasPoToken));

        if (!remoteCipher) {
            // ตัวถอดรหัสในเครื่องแบบทนทาน: ใช้ URL ตรงเมื่อไม่ต้องถอดรหัส และไม่ทำให้ระบบล่มเมื่อ script เปลี่ยน
            source.setCipherManager(new ResilientYoutubeCipherManager());
        }

        // ให้สลับ client อัตโนมัติเมื่อสตรีมหลุด ไม่ว่าจะหลุดที่ตำแหน่งไหน
        try {
            dev.lavalink.youtube.track.YoutubeAudioTrack.BAD_STREAM_POSITION_THRESHOLD_MS = Long.MAX_VALUE;
        } catch (Throwable ignored) {}

        if (cfg.isYoutubeOauthEnabled()) {
            String refreshToken = cfg.getYoutubeOauthRefreshToken();
            source.useOauth2(emptyToNull(refreshToken), refreshToken != null && !refreshToken.isEmpty());
            log.info("[Boombox] YouTube OAuth2 enabled (" + (refreshToken == null || refreshToken.isEmpty()
                    ? "no token yet - run /boombox oauth" : "refresh token loaded") + ").");
        }

        applyProxy(source, cfg.getYoutubeProxy(), log);

        if (!cfg.isYoutubeOauthEnabled() && !hasPoToken && cfg.getYoutubeProxy().isEmpty()) {
            log.warning("[Boombox] YouTube runs without OAuth / poToken / proxy. Hosting providers are often blocked"
                    + " by YouTube - run /boombox oauth if YouTube tracks fail with 'Sign in to confirm'.");
        }
        return source;
    }

    /**
     * เรียง client ตามวิธีปลดบล็อกที่ตั้งค่าไว้ (client แรกที่ใช้ได้จะถูกใช้ก่อน)
     */
    static Client[] buildClients(boolean oauth, boolean poToken) {
        List<Client> clients = new ArrayList<>();
        if (oauth) {
            // OAuth ใช้ได้กับ client ตระกูล TV เท่านั้น → ต้องมาก่อน
            clients.add(new Tv());
            clients.add(new TvHtml5Simply());
        }
        if (poToken) {
            // poToken ใช้กับ client ตระกูล WEB
            clients.add(new Web());
            clients.add(new MWeb());
            clients.add(new WebEmbedded());
        }
        clients.add(new Music());       // ค้นหาด้วย ytmsearch ได้ดี
        clients.add(new AndroidVr());   // ไม่ต้องถอดรหัสลายเซ็น
        if (!oauth) {
            clients.add(new TvHtml5Simply());
        }
        if (!poToken) {
            clients.add(new WebEmbedded());
            clients.add(new Web());
            clients.add(new MWeb());
        }
        clients.add(new Ios());
        if (!oauth) {
            clients.add(new Tv());
        }
        return clients.toArray(new Client[0]);
    }

    /** ตั้ง proxy ให้เฉพาะ YouTube รูปแบบ http://user:pass@host:port */
    private static void applyProxy(YoutubeAudioSourceManager source, String proxyUrl, Logger log) {
        if (proxyUrl == null || proxyUrl.isEmpty()) return;
        try {
            URI uri = URI.create(proxyUrl);
            String scheme = uri.getScheme() == null ? "http" : uri.getScheme().toLowerCase();
            if (!scheme.equals("http") && !scheme.equals("https")) {
                log.warning("[Boombox] youtube.proxy supports only http:// or https:// proxies - ignoring.");
                return;
            }
            if (uri.getHost() == null || uri.getPort() <= 0) {
                log.warning("[Boombox] youtube.proxy must look like http://user:pass@host:port - ignoring.");
                return;
            }
            HttpHost proxy = new HttpHost(uri.getHost(), uri.getPort(), scheme);
            String userInfo = uri.getRawUserInfo();
            BasicCredentialsProvider credentials = null;
            if (userInfo != null && !userInfo.isEmpty()) {
                int colon = userInfo.indexOf(':');
                String user = decode(colon >= 0 ? userInfo.substring(0, colon) : userInfo);
                String pass = colon >= 0 ? decode(userInfo.substring(colon + 1)) : "";
                credentials = new BasicCredentialsProvider();
                credentials.setCredentials(new AuthScope(proxy), new UsernamePasswordCredentials(user, pass));
            }
            final BasicCredentialsProvider creds = credentials;
            source.getHttpInterfaceManager().configureBuilder(builder -> {
                builder.setProxy(proxy);
                if (creds != null) {
                    builder.setDefaultCredentialsProvider(creds);
                }
            });
            log.info("[Boombox] YouTube traffic routed through proxy " + uri.getHost() + ":" + uri.getPort());
        } catch (Exception e) {
            log.warning("[Boombox] Invalid youtube.proxy value: " + e.getMessage());
        }
    }

    private static String decode(String s) {
        return URLDecoder.decode(s, StandardCharsets.UTF_8);
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }
}
