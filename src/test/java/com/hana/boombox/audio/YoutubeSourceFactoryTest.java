package com.hana.boombox.audio;

import dev.lavalink.youtube.clients.Tv;
import dev.lavalink.youtube.clients.Web;
import dev.lavalink.youtube.clients.skeleton.Client;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class YoutubeSourceFactoryTest {

    @Test
    void oauthPutsTvClientFirst() {
        Client[] clients = YoutubeSourceFactory.buildClients(true, false);
        assertInstanceOf(Tv.class, clients[0]);
    }

    @Test
    void poTokenPutsWebClientFirst() {
        Client[] clients = YoutubeSourceFactory.buildClients(false, true);
        assertInstanceOf(Web.class, clients[0]);
    }

    @Test
    void noClientIsListedTwice() {
        for (boolean oauth : new boolean[]{true, false}) {
            for (boolean po : new boolean[]{true, false}) {
                Client[] clients = YoutubeSourceFactory.buildClients(oauth, po);
                long distinct = java.util.Arrays.stream(clients).map(Object::getClass).distinct().count();
                assertEquals(clients.length, distinct, "duplicate client for oauth=" + oauth + " po=" + po);
            }
        }
    }
}
