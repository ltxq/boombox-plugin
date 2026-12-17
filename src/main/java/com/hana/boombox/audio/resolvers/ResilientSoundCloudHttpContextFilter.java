package com.hana.boombox.audio.resolvers;

import com.sedmelluq.discord.lavaplayer.source.soundcloud.SoundCloudClientIdTracker;
import com.sedmelluq.discord.lavaplayer.tools.http.HttpContextFilter;
import com.sedmelluq.discord.lavaplayer.tools.http.HttpContextRetryCounter;
import org.apache.http.HttpResponse;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.client.methods.HttpUriRequest;
import org.apache.http.client.protocol.HttpClientContext;
import org.apache.http.client.utils.URIBuilder;

import java.net.URI;
import java.net.URISyntaxException;

public class ResilientSoundCloudHttpContextFilter implements HttpContextFilter {

    private static final HttpContextRetryCounter retryCounter = new HttpContextRetryCounter("sc-id-retry");
    private final SoundCloudClientIdTracker clientIdTracker;

    public ResilientSoundCloudHttpContextFilter(SoundCloudClientIdTracker clientIdTracker) {
        this.clientIdTracker = clientIdTracker;
    }

    @Override
    public void onContextOpen(HttpClientContext context) {
    }

    @Override
    public void onContextClose(HttpClientContext context) {
    }

    @Override
    public void onRequest(HttpClientContext context, HttpUriRequest request, boolean isRepetition) {
        request.setHeader("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Safari/537.36");
        request.setHeader("Accept", "*/*");
        request.setHeader("Referer", "https://soundcloud.com/");

        retryCounter.handleUpdate(context, isRepetition);

        if (clientIdTracker.isIdFetchContext(context)) {
            return;
        }

        URI uri = request.getURI();
        String host = uri.getHost();
        if (host != null) {
            String lowerHost = host.toLowerCase();
            // NEVER append client_id to CDN, CloudFront, or media streaming domains!
            // Appending extra query params to presigned CloudFront URLs invalidates the cryptographic signature (HTTP 403)
            if (lowerHost.contains("sndcdn.com") || 
                lowerHost.contains("soundcloud.cloud") || 
                lowerHost.contains("cloudfront.net")) {
                return;
            }
        }

        try {
            URIBuilder uriBuilder = new URIBuilder(uri);
            uriBuilder.setParameter("client_id", clientIdTracker.getClientId());
            if (request instanceof HttpRequestBase) {
                ((HttpRequestBase) request).setURI(uriBuilder.build());
            }
        } catch (URISyntaxException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    public boolean onRequestResponse(HttpClientContext context, HttpUriRequest request, HttpResponse response) {
        if (!clientIdTracker.isIdFetchContext(context)) {
            int retryCount = retryCounter.getRetryCount(context);
            if (retryCount >= 1) {
                return false;
            }

            if (response.getStatusLine().getStatusCode() == 401) {
                clientIdTracker.updateClientId();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean onRequestException(HttpClientContext context, HttpUriRequest request, Throwable error) {
        return false;
    }
}
