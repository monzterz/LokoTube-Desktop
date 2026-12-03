/** LOKOTUBE (C) 2026 — the preamp and the built-in curves (offline; kept out of the live `playback` tests). */
package com.lokotube.desktop.audio

import com.lokotube.desktop.playback.Equalizer
import kotlin.math.abs
import kotlin.math.pow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqualizerPreampTest {
    private val flat = Equalizer.encode(List(Equalizer.FREQUENCIES.size) { 0f })

    @Test
    fun noPreampLeavesTheSampleAlone() {
        val eq = Equalizer(48_000)
        eq.process(flat, 0f, 0.5, -0.5)
        assertEquals(0.5, eq.left, 1e-9)
        assertEquals(-0.5, eq.right, 1e-9)
    }

    @Test
    fun minusSixDecibelsHalvesIt() {
        val eq = Equalizer(48_000)
        eq.process(flat, -6f, 0.5, 0.25)
        val half = 10.0.pow(-6.0 / 20.0)
        assertEquals(0.5 * half, eq.left, 1e-9)
        assertEquals(0.25 * half, eq.right, 1e-9)
    }

    @Test
    fun aPositivePreampLiftsIt() {
        val eq = Equalizer(48_000)
        eq.process(flat, 6f, 0.1, 0.1)
        assertEquals(0.1 * 10.0.pow(6.0 / 20.0), eq.left, 1e-9)
    }

    @Test
    fun thePreampStaysInsideItsRange() {
        val loud = Equalizer(48_000)
        loud.process(flat, 999f, 0.1, 0.1)
        assertEquals(0.1 * 10.0.pow(Equalizer.MAX_PREAMP_DB / 20.0), loud.left, 1e-9)

        val quiet = Equalizer(48_000)
        quiet.process(flat, -999f, 0.1, 0.1)
        assertEquals(0.1 * 10.0.pow(Equalizer.MIN_PREAMP_DB / 20.0), quiet.left, 1e-9)
    }

    @Test
    fun everyPresetHasTenBandsInsideTheRange() {
        assertEquals(13, Equalizer.PRESETS.size)
        Equalizer.PRESETS.forEach { (name, values) ->
            assertEquals(name, Equalizer.FREQUENCIES.size, values.size)
            values.forEach { assertTrue("$name has a band at $it dB", abs(it) <= Equalizer.MAX_GAIN_DB) }
        }
    }

    @Test
    fun aBoostIsPulledBackSoItCannotClip() {
        val eq = Equalizer(48_000)
        val bass = Equalizer.encode(listOf(12f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
        var peak = 0.0
        // Three cycles of a full-scale 31 Hz tone, the band the curve boosts hardest.
        repeat(4_800) { index ->
            val sample = kotlin.math.sin(2 * Math.PI * 31 * index / 48_000)
            eq.process(bass, 0f, sample, sample)
            peak = maxOf(peak, abs(eq.left))
        }
        assertTrue("peak $peak", peak <= 1.05)
    }
}
