package com.hana.boombox.audio.resolvers;

import java.util.Locale;

/** สลับคำค้นหา ytsearch:/scsearch: ไปยังแหล่งที่เปิดใช้งานอยู่ */
public final class SearchBackendRouter {

    private SearchBackendRouter() {}

    /**
     * @return query ที่ปรับแล้ว, query เดิมถ้าเป็นลิงก์ตรง, หรือ null ถ้าแหล่งค้นหาทั้งสองถูกปิด
     */
    public static String route(String query, boolean youtubeEnabled, boolean soundcloudEnabled) {
        if (query == null) return null;
        String lower = query.toLowerCase(Locale.ROOT);
        if (lower.startsWith("scsearch:")) {
            String text = query.substring("scsearch:".length());
            if (soundcloudEnabled) return query;
            return youtubeEnabled ? "ytsearch:" + text : null;
        }
        String text;
        if (lower.startsWith("ytsearch:")) {
            text = query.substring("ytsearch:".length());
        } else if (lower.startsWith("ytmsearch:")) {
            text = query.substring("ytmsearch:".length());
        } else {
            return query; // ลิงก์ตรง ให้ตัวตรวจแพลตฟอร์มตัดสิน
        }
        if (youtubeEnabled) return query;
        return soundcloudEnabled ? "scsearch:" + text : null;
    }

    /** คำนำหน้าการค้นหาตามแหล่งที่ใช้ได้ (YouTube ก่อน) หรือ null ถ้าใช้ไม่ได้ทั้งคู่ */
    public static String searchPrefix(boolean youtubeUsable, boolean soundcloudEnabled) {
        if (youtubeUsable) return "ytsearch:";
        if (soundcloudEnabled) return "scsearch:";
        return null;
    }
}
