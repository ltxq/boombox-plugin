package com.hana.boombox.audio;

import java.util.Locale;
import java.util.function.LongSupplier;

/**
 * จำว่า YouTube บล็อก IP ของเซิร์ฟเวอร์อยู่หรือไม่
 *
 * <p>เมื่อเจอข้อความบล็อก ("Sign in to confirm you're not a bot" / "requires login") จะจำไว้ชั่วคราว
 * ระหว่างนั้นเพลง YouTube จะถูกส่งไปเล่นจากแหล่งสำรองทันที ไม่ต้องรอให้ client ทุกตัวล้มเหลวก่อน (เสียเวลาหลายวินาที)
 * พอหมดเวลาจะลอง YouTube ใหม่อีกครั้งเอง
 */
public class YoutubeBlockTracker {

    public static final long DEFAULT_BLOCK_MILLIS = 20 * 60 * 1000L;

    private final LongSupplier clock;
    private final long blockMillis;
    private volatile long blockedUntil = 0;

    public YoutubeBlockTracker() {
        this(System::currentTimeMillis, DEFAULT_BLOCK_MILLIS);
    }

    public YoutubeBlockTracker(LongSupplier clock, long blockMillis) {
        this.clock = clock;
        this.blockMillis = blockMillis;
    }

    public boolean isBlocked() {
        return clock.getAsLong() < blockedUntil;
    }

    /** @return true ถ้าเพิ่งเปลี่ยนจาก "ใช้ได้" เป็น "ถูกบล็อก" (ใช้ตัดสินว่าจะแจ้งแอดมินไหม) */
    public synchronized boolean markBlocked() {
        boolean wasBlocked = isBlocked();
        blockedUntil = clock.getAsLong() + blockMillis;
        return !wasBlocked;
    }

    /** เวลาที่เหลือก่อนลอง YouTube ใหม่ (มิลลิวินาที) 0 ถ้าไม่ได้ถูกบล็อก */
    public long remainingMillis() {
        return Math.max(0, blockedUntil - clock.getAsLong());
    }

    public void clear() {
        blockedUntil = 0;
    }

    /** ตรวจว่า error นี้เป็นการบล็อกจาก YouTube (ไม่ใช่วิดีโอถูกลบ/ติดลิขสิทธิ์) */
    public static boolean isBlockError(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (isBlockMessage(t.getMessage())) return true;
            if (t.getCause() == t) break;
        }
        return false;
    }

    public static boolean isBlockMessage(String message) {
        if (message == null) return false;
        String m = message.toLowerCase(Locale.ROOT);
        return m.contains("sign in to confirm")
                || m.contains("not a bot")
                || m.contains("requires login")
                || m.contains("login_required")
                || m.contains("login required");
    }
}
