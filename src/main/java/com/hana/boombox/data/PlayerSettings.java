package com.hana.boombox.data;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** ค่าตั้งส่วนตัวของผู้เล่นหนึ่งคน (บันทึกถาวร) */
public class PlayerSettings {

    private volatile Float radius;
    private volatile Float volume;
    private volatile String language;        // null = อัตโนมัติ
    private volatile boolean lyrics = true;
    private volatile boolean bossBar = true;
    private volatile boolean muteAll = false;
    private final Set<UUID> mutedOwners = ConcurrentHashMap.newKeySet();

    public Float getRadius() { return radius; }
    public void setRadius(Float radius) { this.radius = radius; }

    public Float getVolume() { return volume; }
    public void setVolume(Float volume) { this.volume = volume; }

    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }

    public boolean isLyrics() { return lyrics; }
    public void setLyrics(boolean lyrics) { this.lyrics = lyrics; }

    public boolean isBossBar() { return bossBar; }
    public void setBossBar(boolean bossBar) { this.bossBar = bossBar; }

    public boolean isMuteAll() { return muteAll; }
    public void setMuteAll(boolean muteAll) { this.muteAll = muteAll; }

    public Set<UUID> getMutedOwners() { return mutedOwners; }

    /** ผู้เล่นคนนี้ (ในฐานะผู้ฟัง) ปิดเสียง boombox ของ owner หรือไม่ */
    public boolean isMuting(UUID owner) {
        return muteAll || mutedOwners.contains(owner);
    }
}
