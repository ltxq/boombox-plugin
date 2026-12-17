package com.hana.boombox.audio.resolvers;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.http.HttpAudioSourceManager;
import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioReference;
import org.apache.http.HttpRequest;
import org.apache.http.HttpResponse;
import org.apache.http.ProtocolException;
import org.apache.http.impl.client.DefaultRedirectStrategy;
import org.apache.http.protocol.HttpContext;

import java.net.URI;

/**
 * เล่นไฟล์เสียงจากลิงก์ตรง แต่บล็อกปลายทางที่เป็น IP ภายใน ทั้งลิงก์แรกและทุกครั้งที่ถูก redirect
 */
public class SafeHttpAudioSourceManager extends HttpAudioSourceManager {

    public SafeHttpAudioSourceManager() {
        super();
        configureBuilder(builder -> builder.setRedirectStrategy(new DefaultRedirectStrategy() {
            @Override
            public URI getLocationURI(HttpRequest request, HttpResponse response, HttpContext context)
                    throws ProtocolException {
                URI target = super.getLocationURI(request, response, context);
                if (!UrlSafety.isSafePublicUrl(target.toString())) {
                    throw new ProtocolException("Redirect to a non-public address was blocked");
                }
                return target;
            }
        }));
    }

    @Override
    public AudioItem loadItem(AudioPlayerManager manager, AudioReference reference) {
        String identifier = reference.identifier;
        if (identifier != null && (identifier.startsWith("http://") || identifier.startsWith("https://"))
                && !UrlSafety.isSafePublicUrl(identifier)) {
            throw new FriendlyException("ลิงก์นี้ชี้ไปยังที่อยู่ภายใน ไม่อนุญาตให้เล่น",
                    FriendlyException.Severity.COMMON, null);
        }
        return super.loadItem(manager, reference);
    }
}
