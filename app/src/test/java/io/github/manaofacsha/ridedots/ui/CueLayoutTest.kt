package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CueLayoutTest {
    @Test fun phoneKeepsSidesOnly() {
        val p = CueLayout.plan(411, frameDots = true)
        assertEquals(listOf(CueLayout.Edge.LEFT, CueLayout.Edge.RIGHT), p.edges)
        assertEquals(1f, p.scale, 0f)
        assertFalse(p.frame)
    }

    @Test fun foldedCoverIsPhone() = assertFalse(CueLayout.plan(344, true).frame)

    @Test fun unfoldedAndTabletGetFrameAndBiggerDots() {
        for (sw in listOf(600, 674, 707, 800)) {
            val p = CueLayout.plan(sw, frameDots = true)
            assertTrue("$sw", p.frame); assertEquals(4, p.edges.size)
            assertEquals(CueLayout.LARGE_SCALE, p.scale, 0f)
        }
    }

    @Test fun frameCanBeTurnedOffButDotsStayBig() {
        val p = CueLayout.plan(674, frameDots = false)
        assertFalse(p.frame); assertEquals(CueLayout.LARGE_SCALE, p.scale, 0f)
    }

    @Test fun topBottomSpacingMatchesSides() {
        // 화면 높이 2208px 에 8개 → 간격 276px. 폭 1768px 이면 약 6개(같은 간격)
        assertEquals(6, CueLayout.countAlong(1768f, 2208f, 8))
        assertEquals(3, CueLayout.countAlong(200f, 2208f, 8)) // 최소 3개
    }
}
