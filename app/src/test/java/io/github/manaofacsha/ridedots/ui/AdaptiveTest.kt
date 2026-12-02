package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 실제 기기 창 크기(dp)로 배치 판단을 고정한다. 기기 폭 출처·추정은 docs/FOLDABLE.md. */
class AdaptiveTest {
    @Test fun phonesStayAsIs() {
        val s = Adaptive.spec(411, 891) // 일반 폰 세로
        assertEquals(Adaptive.Size.COMPACT, s.size)
        assertFalse(s.rail); assertFalse(s.twoPane); assertEquals(null, s.maxContentDp)
    }

    @Test fun foldedCoverScreenIsPhone() {
        assertFalse(Adaptive.spec(344, 882).rail) // 접은 Z 폴드 바깥 화면(좁고 김)
        assertFalse(Adaptive.spec(360, 780).rail)
    }

    @Test fun unfoldedPortraitGetsRailSingleColumn() {
        for ((w, h) in listOf(673 to 841, 690 to 829, 707 to 823)) { // 7.6in 에뮬레이터, Z 폴드5, Z 폴드6 안쪽 세로 [추정]
            val s = Adaptive.spec(w, h)
            assertEquals(Adaptive.Size.MEDIUM, s.size)
            assertTrue(s.rail); assertFalse("$w 는 두 칸이면 한 칸이 300dp 아래", s.twoPane)
            assertEquals(Adaptive.MAX_CONTENT_DP, s.maxContentDp)
        }
    }

    @Test fun unfoldedLandscapeGetsTwoPanes() {
        for ((w, h) in listOf(841 to 673, 829 to 690, 823 to 707, 1280 to 800)) {
            val s = Adaptive.spec(w, h)
            assertTrue("$w x $h", s.twoPane); assertTrue(s.rail)
        }
    }

    @Test fun landscapePhoneGetsRailNoTwoPane() {
        val s = Adaptive.spec(891, 411)
        assertTrue(s.rail); assertFalse("높이가 낮으면 두 칸 안 함", s.twoPane)
    }

    @Test fun splitScreenHalfIsPhone() {
        // 펼친 폴더블에서 창 나누기로 반만 쓰면 좁은 폰처럼
        assertFalse(Adaptive.spec(336, 841).rail)
    }

    // 접히는 선(에뮬레이터 7.6in 폴더블 실측 좌표 px)
    private val bookHinge = Adaptive.Hinge(vertical = true, halfOpened = false, left = 884, top = 0, right = 885, bottom = 2208)

    @Test fun verticalHingeSplitsAtHingeWithBottomTabs() {
        val s = Adaptive.spec(674, 757, bookHinge)
        assertEquals(Adaptive.Mode.HINGE_SPLIT, s.mode)
        assertTrue(s.twoPane); assertFalse("두 칸이 폰 한 대 폭이 되게 세로 탭을 안 씀", s.rail)
        assertEquals(Adaptive.Mode.HINGE_SPLIT, Adaptive.spec(674, 757, bookHinge.copy(halfOpened = true)).mode)
    }

    @Test fun horizontalHalfOpenedIsTabletop() {
        val h = Adaptive.Hinge(vertical = false, halfOpened = true, left = 0, top = 883, right = 2208, bottom = 884)
        val s = Adaptive.spec(841, 589, h)
        assertEquals(Adaptive.Mode.TABLETOP, s.mode)
        assertFalse(s.twoPane); assertFalse(s.rail)
    }

    @Test fun horizontalFlatHingeFallsBackToSize() {
        val h = Adaptive.Hinge(vertical = false, halfOpened = false, left = 0, top = 883, right = 2208, bottom = 884)
        assertEquals(Adaptive.Mode.RAIL_TWO_PANE, Adaptive.spec(841, 589, h).mode)
    }

    @Test fun narrowWindowIgnoresHinge() {
        // 창 나누기로 좁아진 창에 접히는 선이 걸쳐도 폰 배치
        assertEquals(Adaptive.Mode.PHONE, Adaptive.spec(336, 757, bookHinge).mode)
    }
}
