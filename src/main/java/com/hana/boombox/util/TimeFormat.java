package com.hana.boombox.util;

/** แปลงเวลาเพลงไปมาระหว่างมิลลิวินาทีกับข้อความ เช่น 3:05 หรือ 1:02:03 */
public final class TimeFormat {

    private TimeFormat() {}

    public static String format(long millis) {
        if (millis < 0 || millis == Long.MAX_VALUE) return "LIVE";
        long total = millis / 1000;
        long h = total / 3600;
        long m = (total % 3600) / 60;
        long s = total % 60;
        return h > 0 ? String.format("%d:%02d:%02d", h, m, s) : String.format("%d:%02d", m, s);
    }

    /**
     * อ่านเวลา: "90", "1:30", "1:02:03" เป็นมิลลิวินาที
     * @return -1 ถ้ารูปแบบไม่ถูกต้อง
     */
    public static long parse(String text) {
        if (text == null || text.isBlank()) return -1;
        String[] parts = text.trim().split(":");
        if (parts.length > 3) return -1;
        long total = 0;
        try {
            for (int i = 0; i < parts.length; i++) {
                long v = Long.parseLong(parts[i]);
                if (v < 0) return -1;
                if (i > 0 && v >= 60) return -1;
                total = total * 60 + v;
            }
        } catch (NumberFormatException e) {
            return -1;
        }
        return total * 1000;
    }

    /** แถบความคืบหน้าแบบข้อความ ยาว width ช่อง */
    public static String bar(long position, long duration, int width) {
        int filled = duration <= 0 ? 0 : (int) Math.round((double) Math.min(position, duration) / duration * width);
        StringBuilder sb = new StringBuilder(width);
        for (int i = 0; i < width; i++) sb.append(i < filled ? '━' : '─');
        return sb.toString();
    }
}
