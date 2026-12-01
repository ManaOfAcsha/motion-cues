package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.context.Ctx
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class RideTrackerTest {
    @Test fun minute_features_and_dose5() {
        val t = RideTracker(9)
        // 에너지가 1초에 0.01씩(분당 0.6) 쌓임, 화면은 늘 켜짐
        for (s in 0..(12 * 60)) t.tick(s.toDouble(), sqrt(0.01 * s), 0.2, true, Ctx.ROAD)
        assertEquals(12, t.minutes.size)
        val last = t.minutes.last()
        assertEquals(12, last.minute)
        assertEquals(sqrt(0.6 * 5), last.dose5, 0.05)
        assertEquals(1.0, last.screen, 0.02)
    }

    @Test fun screen_away_in_vehicle_is_a_weak_signal() {
        val t = RideTracker(9)
        var s = 0.0
        repeat(4 * 60) { t.tick(s, 1.0, 0.1, true, Ctx.ROAD); s++ }       // 4분 보기
        repeat(6 * 60) { t.tick(s, 1.0, 0.1, false, Ctx.UNKNOWN); s++ }   // 6분 안 봄
        assertEquals(listOf(SignalEvent(Signal.SCREEN_AWAY, 4)), t.signals)
        assertTrue(t.longestUseSec >= 239)
    }

    @Test fun short_glance_or_walking_off_is_not_a_signal() {
        val a = RideTracker(9); var s = 0.0
        repeat(60) { a.tick(s, 1.0, 0.1, true, Ctx.ROAD); s++ }           // 1분만 봄
        repeat(10 * 60) { a.tick(s, 1.0, 0.1, false, Ctx.UNKNOWN); s++ }
        assertTrue(a.signals.isEmpty())
        val b = RideTracker(9); s = 0.0
        repeat(5 * 60) { b.tick(s, 1.0, 0.1, true, Ctx.WALKING); s++ }    // 걷다가 끔 = 내렸을 수 있음
        repeat(10 * 60) { b.tick(s, 1.0, 0.1, false, Ctx.WALKING); s++ }
        assertTrue(b.signals.isEmpty())
    }

    @Test fun stop_early_only_in_vehicle_after_5min() {
        val a = RideTracker(9); a.onUserStop(200.0, Ctx.ROAD); assertTrue(a.signals.isEmpty())
        val b = RideTracker(9); b.onUserStop(400.0, Ctx.STILL); assertTrue(b.signals.isEmpty())
        val c = RideTracker(9); c.onUserStop(400.0, Ctx.ROAD); assertEquals(Signal.STOP_EARLY, c.signals.single().type)
        c.onBreathOpened(500.0); assertEquals(2, c.signals.size)
    }
}
