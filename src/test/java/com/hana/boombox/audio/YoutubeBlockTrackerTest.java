package com.hana.boombox.audio;

import com.sedmelluq.discord.lavaplayer.tools.FriendlyException;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

class YoutubeBlockTrackerTest {

    @Test
    void blockExpiresAfterConfiguredTime() {
        AtomicLong now = new AtomicLong(1_000);
        YoutubeBlockTracker tracker = new YoutubeBlockTracker(now::get, 60_000);
        assertFalse(tracker.isBlocked());
        assertTrue(tracker.markBlocked(), "first block should report a state change");
        assertTrue(tracker.isBlocked());
        assertFalse(tracker.markBlocked(), "repeated block should not re-notify");
        now.addAndGet(60_001);
        assertFalse(tracker.isBlocked());
        assertTrue(tracker.markBlocked(), "block after expiry is a new state change");
    }

    @Test
    void clearUnblocksImmediately() {
        YoutubeBlockTracker tracker = new YoutubeBlockTracker(() -> 0L, 60_000);
        tracker.markBlocked();
        tracker.clear();
        assertFalse(tracker.isBlocked());
    }

    @Test
    void detectsBlockMessagesFromServerLogs() {
        // ข้อความจริงจาก log4.txt / log5.txt ของเซิร์ฟเวอร์
        String allClients = "(yts.version: 2be8e54-SNAPSHOT) All clients failed to load the item.\n"
                + "Client [ANDROID] failed: This video requires login.\n"
                + "Client [TVHTML5_SIMPLY] failed: Sign in to confirm you’re not a bot";
        assertTrue(YoutubeBlockTracker.isBlockMessage(allClients));
        assertTrue(YoutubeBlockTracker.isBlockError(
                new FriendlyException("Something broke", FriendlyException.Severity.SUSPICIOUS,
                        new RuntimeException(allClients))));
    }

    @Test
    void ignoresNormalUnavailableVideos() {
        assertFalse(YoutubeBlockTracker.isBlockMessage("This video is unavailable"));
        assertFalse(YoutubeBlockTracker.isBlockMessage("Video unavailable: copyright claim"));
        assertFalse(YoutubeBlockTracker.isBlockError(null));
    }
}
