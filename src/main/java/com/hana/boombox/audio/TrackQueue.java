package com.hana.boombox.audio;

import com.sedmelluq.discord.lavaplayer.track.AudioTrack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedList;
import java.util.List;

public class TrackQueue {

    public enum LoopMode {
        OFF, TRACK, PLAYLIST;

        /** key ของชื่อโหมดในไฟล์ภาษา */
        public String langKey() {
            return "loop.mode." + name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private AudioTrack currentTrack;
    private final LinkedList<AudioTrack> queue = new LinkedList<>();
    private final List<AudioTrack> history = new ArrayList<>();
    private LoopMode loopMode = LoopMode.OFF;

    public synchronized boolean enqueue(AudioTrack track, int maxSize) {
        if (queue.size() >= maxSize) {
            return false;
        }
        queue.add(track);
        return true;
    }

    public synchronized int enqueueAll(List<AudioTrack> tracks, int maxSize) {
        int added = 0;
        for (AudioTrack track : tracks) {
            if (queue.size() >= maxSize) break;
            queue.add(track);
            added++;
        }
        return added;
    }

    public synchronized void markCurrentTrackFailed() {
        this.currentTrack = null;
    }

    /** เพลงถัดไปเมื่อเพลงเล่นจบเอง (เคารพโหมดวนเพลงเดียว) */
    public synchronized AudioTrack nextTrack() {
        if (loopMode == LoopMode.TRACK && currentTrack != null) {
            // วนเพลงเดิม: ไม่บันทึกลง history ไม่งั้น history จะโตไม่หยุด
            currentTrack = currentTrack.makeClone();
            return currentTrack;
        }
        return advance();
    }

    /** ข้ามไปเพลงถัดไปในคิวจริงๆ (ใช้กับ /skip) แม้เปิดโหมดวนเพลงเดียวอยู่ */
    public synchronized AudioTrack skipTrack() {
        return advance();
    }

    private AudioTrack advance() {
        if (currentTrack != null) {
            history.add(currentTrack.makeClone());
        }

        if (queue.isEmpty() && loopMode == LoopMode.PLAYLIST && !history.isEmpty()) {
            for (AudioTrack track : history) {
                queue.add(track.makeClone());
            }
            history.clear();
        }

        currentTrack = queue.poll();
        return currentTrack;
    }

    /** เพลงปัจจุบันตามด้วยคิว (ใช้บันทึกเป็นเพลย์ลิสต์) */
    public synchronized List<AudioTrack> snapshot() {
        List<AudioTrack> list = new ArrayList<>();
        if (currentTrack != null) list.add(currentTrack);
        list.addAll(queue);
        return list;
    }

    public synchronized boolean isEmpty() {
        return queue.isEmpty();
    }

    public synchronized void shuffle() {
        Collections.shuffle(queue);
    }

    public synchronized void clear() {
        queue.clear();
        history.clear();
    }

    public synchronized List<AudioTrack> getQueue() {
        return Collections.unmodifiableList(new ArrayList<>(queue));
    }

    public synchronized AudioTrack getCurrentTrack() {
        return currentTrack;
    }

    public synchronized void setCurrentTrack(AudioTrack currentTrack) {
        this.currentTrack = currentTrack;
    }

    public LoopMode getLoopMode() {
        return loopMode;
    }

    public void setLoopMode(LoopMode loopMode) {
        this.loopMode = loopMode;
    }

    public LoopMode cycleLoopMode() {
        switch (loopMode) {
            case OFF:
                this.loopMode = LoopMode.TRACK;
                break;
            case TRACK:
                this.loopMode = LoopMode.PLAYLIST;
                break;
            case PLAYLIST:
            default:
                this.loopMode = LoopMode.OFF;
                break;
        }
        return this.loopMode;
    }
}
