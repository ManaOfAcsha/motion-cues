package io.github.manaofacsha.ridedots.context

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LookAwayTimerTest {
    /** 1초마다 [sec] 초 동안 부르고, 알린 횟수를 돌려준다. */
    private fun run(t: LookAwayTimer, startSec: Long, sec: Long, screenOn: Boolean = true, inVehicle: Boolean = true): Int {
        var n = 0
        for (s in startSec until startSec + sec) if (t.tick(s * 1000, screenOn, inVehicle)) n++
        return n
    }

    @Test fun remindsAfterFifteenMinutesOfWatchingInVehicle() {
        val t = LookAwayTimer()
        assertEquals(0, run(t, 0, 15 * 60))           // 0~899초: 899초만 셈
        assertTrue(t.tick(900_000, true, true))       // 900초째 딱 한 번
        assertEquals(0L, t.watchedMs)
    }

    @Test fun remindsAgainAfterAnotherInterval() {
        val t = LookAwayTimer()
        assertEquals(2, run(t, 0, 30 * 60 + 1))
    }

    @Test fun neverWhenNotInVehicle() {
        val t = LookAwayTimer()
        assertEquals(0, run(t, 0, 60 * 60, inVehicle = false))
        assertEquals(0L, t.watchedMs)
    }

    @Test fun stoppedOrWalkingPausesButDoesNotReset() {
        val t = LookAwayTimer()
        run(t, 0, 10 * 60 + 1)                         // 10분 봄
        run(t, 10 * 60 + 1, 5 * 60, inVehicle = false) // 신호 대기 5분: 멈춤
        assertEquals(600_000L, t.watchedMs)
        assertEquals(1, run(t, 15 * 60 + 1, 5 * 60))   // 다시 5분 타면 알림
    }

    @Test fun screenOffLongEnoughCountsAsRest() {
        val t = LookAwayTimer()
        run(t, 0, 10 * 60 + 1)
        run(t, 10 * 60 + 1, 21, screenOn = false)      // 20초 넘게 꺼짐 → 눈 쉼
        assertEquals(0L, t.watchedMs)
        assertEquals(0, run(t, 10 * 60 + 22, 10 * 60))  // 다시 15분이 차야 알림
    }

    @Test fun briefScreenOffDoesNotReset() {
        val t = LookAwayTimer()
        run(t, 0, 10 * 60 + 1)
        run(t, 10 * 60 + 1, 5, screenOn = false)        // 5초만 꺼짐
        assertEquals(600_000L, t.watchedMs)
        assertEquals(1, run(t, 10 * 60 + 6, 5 * 60 + 1))
    }

    @Test fun postponeStartsOver() {
        val t = LookAwayTimer()
        run(t, 0, 14 * 60)
        t.postpone()
        assertEquals(0, run(t, 14 * 60, 14 * 60))
    }

    @Test fun clockJumpIsCapped() {
        val t = LookAwayTimer()
        assertFalse(t.tick(0, true, true))
        assertFalse(t.tick(60 * 60_000L, true, true))  // 1시간 건너뜀 → 5초만 셈
        assertEquals(LookAwayTimer.MAX_STEP_MS, t.watchedMs)
    }

    @Test fun resetClearsEverything() {
        val t = LookAwayTimer()
        run(t, 0, 14 * 60)
        t.reset()
        assertEquals(0L, t.watchedMs)
        assertEquals(0, run(t, 100_000, 14 * 60))
    }
}
