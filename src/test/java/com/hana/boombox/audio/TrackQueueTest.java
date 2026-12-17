package com.hana.boombox.audio;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class TrackQueueTest {

    /** สร้าง track ปลอมที่ makeClone() คืน track ใหม่ชื่อเดิม */
    private static AudioTrack track(String title) {
        AudioTrack t = mock(AudioTrack.class);
        AudioTrackInfo info = new AudioTrackInfo(title, "artist", 200_000, title, false, "uri");
        when(t.getInfo()).thenReturn(info);
        when(t.makeClone()).thenAnswer(inv -> track(title));
        return t;
    }

    private static String title(AudioTrack t) {
        return t == null ? null : t.getInfo().title;
    }

    @Test
    void nextTrackPlaysInOrder() {
        TrackQueue q = new TrackQueue();
        q.enqueue(track("a"), 10);
        q.enqueue(track("b"), 10);
        assertEquals("a", title(q.nextTrack()));
        assertEquals("b", title(q.nextTrack()));
        assertNull(q.nextTrack());
    }

    @Test
    void enqueueRespectsMaxSize() {
        TrackQueue q = new TrackQueue();
        assertTrue(q.enqueue(track("a"), 1));
        assertFalse(q.enqueue(track("b"), 1));
        assertEquals(1, q.getQueue().size());
    }

    @Test
    void loopTrackRepeatsCurrentOnNaturalEnd() {
        TrackQueue q = new TrackQueue();
        q.setCurrentTrack(track("a"));
        q.enqueue(track("b"), 10);
        q.setLoopMode(TrackQueue.LoopMode.TRACK);
        assertEquals("a", title(q.nextTrack()));
        assertEquals("a", title(q.nextTrack()));
        assertEquals(1, q.getQueue().size(), "queue must not be consumed while looping one song");
    }

    @Test
    void skipAdvancesEvenInLoopTrackMode() {
        TrackQueue q = new TrackQueue();
        q.setCurrentTrack(track("a"));
        q.enqueue(track("b"), 10);
        q.setLoopMode(TrackQueue.LoopMode.TRACK);
        assertEquals("b", title(q.skipTrack()));
    }

    @Test
    void loopPlaylistRefillsFromHistory() {
        TrackQueue q = new TrackQueue();
        q.enqueue(track("a"), 10);
        q.enqueue(track("b"), 10);
        q.setLoopMode(TrackQueue.LoopMode.PLAYLIST);
        assertEquals("a", title(q.nextTrack()));
        assertEquals("b", title(q.nextTrack()));
        assertEquals("a", title(q.nextTrack()));
        assertEquals("b", title(q.nextTrack()));
    }

    @Test
    void clearEmptiesQueueAndHistory() {
        TrackQueue q = new TrackQueue();
        q.enqueue(track("a"), 10);
        q.nextTrack();
        q.clear();
        q.setLoopMode(TrackQueue.LoopMode.PLAYLIST);
        q.markCurrentTrackFailed();
        assertNull(q.nextTrack());
    }

    @Test
    void shuffleKeepsAllTracks() {
        TrackQueue q = new TrackQueue();
        for (int i = 0; i < 20; i++) q.enqueue(track("t" + i), 50);
        q.shuffle();
        assertEquals(20, q.getQueue().size());
    }

    @Test
    void cycleLoopModeGoesOffTrackPlaylistOff() {
        TrackQueue q = new TrackQueue();
        assertEquals(TrackQueue.LoopMode.TRACK, q.cycleLoopMode());
        assertEquals(TrackQueue.LoopMode.PLAYLIST, q.cycleLoopMode());
        assertEquals(TrackQueue.LoopMode.OFF, q.cycleLoopMode());
    }
}
