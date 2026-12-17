package com.hana.boombox.util;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UtilTest {

    @Test
    void formatsTime() {
        assertEquals("0:05", TimeFormat.format(5_000));
        assertEquals("3:05", TimeFormat.format(185_000));
        assertEquals("1:02:03", TimeFormat.format(3_723_000));
        assertEquals("LIVE", TimeFormat.format(Long.MAX_VALUE));
    }

    @Test
    void parsesTime() {
        assertEquals(90_000, TimeFormat.parse("90"));
        assertEquals(90_000, TimeFormat.parse("1:30"));
        assertEquals(3_723_000, TimeFormat.parse("1:02:03"));
        assertEquals(-1, TimeFormat.parse("1:75"));
        assertEquals(-1, TimeFormat.parse("abc"));
        assertEquals(-1, TimeFormat.parse(""));
        assertEquals(-1, TimeFormat.parse("1:2:3:4"));
    }

    @Test
    void drawsProgressBar() {
        assertEquals("━━━━━─────", TimeFormat.bar(50, 100, 10));
        assertEquals("──────────", TimeFormat.bar(0, 0, 10));
        assertEquals("━━━━━━━━━━", TimeFormat.bar(200, 100, 10));
    }

    @Test
    void resolvesPermissionLimits() {
        List<String> perms = List.of("hanaboombox.limit.radius.20", "hanaboombox.limit.radius.50",
                "hanaboombox.limit.queue.10", "hanaboombox.play");
        assertEquals(50, PermissionLimits.resolve(perms, "radius", 100));
        assertEquals(10, PermissionLimits.resolve(perms, "queue", 50));
        assertEquals(7, PermissionLimits.resolve(perms, "duration", 7));
        assertEquals(PermissionLimits.UNLIMITED,
                PermissionLimits.resolve(List.of("hanaboombox.limit.queue.unlimited"), "queue", 50));
    }
}
