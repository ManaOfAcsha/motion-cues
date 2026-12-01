package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BreathPacerTest {
    @Test fun sixPerMinute() = assertEquals(6f, BreathPacer.perMinute, 1e-6f)

    @Test fun phases() {
        val a = BreathPacer.at(0); assertTrue(a.inhale); assertEquals(0f, a.size, 1e-3f); assertEquals(4, a.secondsLeft)
        val b = BreathPacer.at(3_999); assertTrue(b.inhale); assertTrue(b.size > 0.99f)
        val c = BreathPacer.at(4_000); assertFalse(c.inhale); assertEquals(1f, c.size, 1e-3f); assertEquals(6, c.secondsLeft)
        val d = BreathPacer.at(9_999); assertFalse(d.inhale); assertTrue(d.size < 0.01f)
        assertEquals(BreathPacer.at(1_234), BreathPacer.at(1_234 + 10 * BreathPacer.CYCLE_MS))
    }
}
