package com.hana.boombox.lyrics;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** เนื้อเพลงหนึ่งบรรทัดพร้อมเวลาเริ่ม (มิลลิวินาที) */
public record LyricLine(long timeMillis, String text) {

    private static final Pattern TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");

    /** แปลงข้อความรูปแบบ LRC ("[01:23.45] text") เป็นรายการเรียงตามเวลา */
    public static List<LyricLine> parseLrc(String lrc) {
        List<LyricLine> out = new ArrayList<>();
        if (lrc == null) return out;
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = TAG.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                String frac = m.group(3);
                long ms = 0;
                if (frac != null) {
                    ms = Long.parseLong(frac);
                    if (frac.length() == 1) ms *= 100;
                    else if (frac.length() == 2) ms *= 10;
                }
                times.add(min * 60_000 + sec * 1000 + ms);
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = raw.substring(end).trim();
            for (long t : times) out.add(new LyricLine(t, text));
        }
        out.sort((a, b) -> Long.compare(a.timeMillis, b.timeMillis));
        return out;
    }

    /** ดัชนีของบรรทัดที่กำลังร้อง ณ เวลา position หรือ -1 ถ้ายังไม่ถึงบรรทัดแรก */
    public static int indexAt(List<LyricLine> lines, long position) {
        int lo = 0, hi = lines.size() - 1, found = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMillis <= position) {
                found = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return found;
    }
}
