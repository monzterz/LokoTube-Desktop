/** LOKOTUBE (C) 2026 — which watch positions are worth keeping (offline). */
package com.lokotube.desktop.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoPositionsTest {
    @Test
    fun onlyTheMiddleOfALongVideoIsWorthKeeping() {
        assertTrue(VideoPositions.worthRemembering(30_000, 600_000))
        assertTrue(VideoPositions.worthRemembering(VideoPositions.MIN_RESUME_MS, 600_000))
        assertFalse(VideoPositions.worthRemembering(VideoPositions.MIN_RESUME_MS - 1, 600_000))
        assertTrue(VideoPositions.worthRemembering(570_000, 600_000))
        assertFalse(VideoPositions.worthRemembering(571_000, 600_000))
    }

    @Test
    fun shortsAndLengthlessStreamsAreNeverRemembered() {
        assertFalse(VideoPositions.worthRemembering(20_000, VideoPositions.MIN_DURATION_MS - 1))
        assertFalse(VideoPositions.worthRemembering(10_000, 0))
    }
}
