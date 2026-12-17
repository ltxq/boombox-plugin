package com.hana.boombox.lyrics;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LyricsTest {

    @Test
    void parsesLrcAndSortsByTime() {
        List<LyricLine> lines = LyricLine.parseLrc("""
                [ar:Someone]
                [00:12.50] second
                [00:01.00]first
                [01:02.3][01:30.25] chorus
                not a lyric line
                """);
        assertEquals(4, lines.size());
        assertEquals(new LyricLine(1000, "first"), lines.get(0));
        assertEquals(new LyricLine(12500, "second"), lines.get(1));
        assertEquals(new LyricLine(62300, "chorus"), lines.get(2));
        assertEquals(new LyricLine(90250, "chorus"), lines.get(3));
    }

    @Test
    void indexAtFindsCurrentLine() {
        List<LyricLine> lines = LyricLine.parseLrc("[00:01.00]a\n[00:05.00]b\n[00:09.00]c");
        assertEquals(-1, LyricLine.indexAt(lines, 500));
        assertEquals(0, LyricLine.indexAt(lines, 1000));
        assertEquals(1, LyricLine.indexAt(lines, 8999));
        assertEquals(2, LyricLine.indexAt(lines, 100_000));
        assertEquals(-1, LyricLine.indexAt(List.of(), 1000));
    }

    @Test
    void guessesArtistAndTitleFromVideoTitles() {
        assertArrayEquals(new String[]{"Rick Astley", "Never Gonna Give You Up"},
                LyricsService.guessArtistAndTitle("RickAstleyVEVO",
                        "Rick Astley - Never Gonna Give You Up (Official Video) [4K Remaster]"));
        assertArrayEquals(new String[]{"YOASOBI", "アイドル"},
                LyricsService.guessArtistAndTitle("YOASOBI - Topic", "アイドル"));
        assertArrayEquals(new String[]{"Artist", "Song"},
                LyricsService.guessArtistAndTitle("uploader", "Artist – Song ft. Guest"));
    }
}
