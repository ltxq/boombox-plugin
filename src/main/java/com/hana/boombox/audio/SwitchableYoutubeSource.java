package com.hana.boombox.audio;

import com.sedmelluq.discord.lavaplayer.player.AudioPlayerManager;
import com.sedmelluq.discord.lavaplayer.source.AudioSourceManager;
import com.sedmelluq.discord.lavaplayer.track.AudioItem;
import com.sedmelluq.discord.lavaplayer.track.AudioReference;
import com.sedmelluq.discord.lavaplayer.track.AudioTrack;
import com.sedmelluq.discord.lavaplayer.track.AudioTrackInfo;
import dev.lavalink.youtube.YoutubeAudioSourceManager;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;

/**
 * ตัวห่อ YouTube source ที่สลับตัวจริงข้างในได้ระหว่างเซิร์ฟเวอร์รันอยู่
 * (Lavaplayer ไม่มีวิธีถอด source manager ออก จึงลงทะเบียนตัวห่อนี้แทน)
 * ใช้ตอนทำ OAuth สำเร็จ เพื่อให้ client ที่รองรับ OAuth ขึ้นมาก่อนทันทีโดยไม่ต้องรีสตาร์ท
 */
public class SwitchableYoutubeSource implements AudioSourceManager {

    private volatile YoutubeAudioSourceManager delegate;

    public SwitchableYoutubeSource(YoutubeAudioSourceManager initial) {
        this.delegate = initial;
    }

    public YoutubeAudioSourceManager current() {
        return delegate;
    }

    /** สลับไปใช้ตัวใหม่ แล้วปิดตัวเก่า (เพลงที่กำลังเล่นจากตัวเก่ายังเล่นต่อได้จนจบ) */
    public void swap(YoutubeAudioSourceManager next) {
        YoutubeAudioSourceManager old = this.delegate;
        this.delegate = next;
        if (old != null && old != next) {
            try {
                old.shutdown();
            } catch (Exception ignored) {}
        }
    }

    @Override
    public String getSourceName() {
        return delegate.getSourceName();
    }

    @Override
    public AudioItem loadItem(AudioPlayerManager manager, AudioReference reference) {
        return delegate.loadItem(manager, reference);
    }

    @Override
    public boolean isTrackEncodable(AudioTrack track) {
        return delegate.isTrackEncodable(track);
    }

    @Override
    public void encodeTrack(AudioTrack track, DataOutput output) throws IOException {
        delegate.encodeTrack(track, output);
    }

    @Override
    public AudioTrack decodeTrack(AudioTrackInfo trackInfo, DataInput input) throws IOException {
        return delegate.decodeTrack(trackInfo, input);
    }

    @Override
    public void shutdown() {
        delegate.shutdown();
    }
}
