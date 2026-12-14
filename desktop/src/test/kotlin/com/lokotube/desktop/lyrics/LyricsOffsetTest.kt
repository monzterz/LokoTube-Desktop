/** LOKOTUBE (C) 2026 — the LRC offset tag moves every line instead of being dropped (offline). */
package com.lokotube.desktop.lyrics

import com.lokotube.music.lyrics.LyricsUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsOffsetTest {
    private val withPositiveOffset =
        """
        [ti:Test]
        [offset:1200]
        [00:10.00]first
        [00:20.50]second
        """.trimIndent()

    @Test
    fun aPositiveOffsetBringsEveryLineForwardByIt() {
        // LRC's offset is positive when the lines are sung sooner: 10.0 s → 8.8 s, 20.5 s → 19.3 s.
        val lines = LyricsUtils.parseLyrics(withPositiveOffset)
        assertEquals(8_800L, lines[0].time)
        assertEquals(19_300L, lines[1].time)
    }

    @Test
    fun aNegativeOffsetPushesEveryLineLater() {
        val lines = LyricsUtils.parseLyrics("[offset:-500]\n[00:10.00]first")
        assertEquals(10_500L, lines[0].time)
    }

    @Test
    fun withoutATagTheTimesAreTheFileS() {
        val lines = LyricsUtils.parseLyrics("[00:10.00]first\n[00:20.50]second")
        assertEquals(10_000L, lines[0].time)
        assertEquals(20_500L, lines[1].time)
    }

    @Test
    fun aLineIsNeverMovedBeforeTheStart() {
        val lines = LyricsUtils.parseLyrics("[offset:3000]\n[00:01.00]first")
        assertEquals(0L, lines[0].time)
    }
}