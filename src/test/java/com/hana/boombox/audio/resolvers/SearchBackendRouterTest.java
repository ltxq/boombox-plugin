package com.hana.boombox.audio.resolvers;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SearchBackendRouterTest {

    @Test
    void keepsYoutubeSearchWhenYoutubeEnabled() {
        assertEquals("ytsearch:song", SearchBackendRouter.route("ytsearch:song", true, true));
    }

    @Test
    void switchesYoutubeSearchToSoundcloudWhenYoutubeDisabled() {
        assertEquals("scsearch:song", SearchBackendRouter.route("ytsearch:song", false, true));
        assertEquals("scsearch:song", SearchBackendRouter.route("ytmsearch:song", false, true));
    }

    @Test
    void switchesSoundcloudSearchToYoutubeWhenSoundcloudDisabled() {
        assertEquals("ytsearch:song", SearchBackendRouter.route("scsearch:song", true, false));
    }

    @Test
    void returnsNullWhenBothSearchBackendsDisabled() {
        assertNull(SearchBackendRouter.route("ytsearch:song", false, false));
        assertNull(SearchBackendRouter.route("scsearch:song", false, false));
    }

    @Test
    void leavesDirectLinksUntouched() {
        String url = "https://www.youtube.com/watch?v=abc";
        assertEquals(url, SearchBackendRouter.route(url, false, false));
    }
}
