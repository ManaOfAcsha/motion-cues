package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2026-12-17 XR 점 띠가 앱 창을 피하는지(에뮬 수치: 오버레이 2560×2558, 기본 앱 창 2048×1280px). */
class XrBandTest {
    private val ow = 2560f; private val oh = 2558f
    private val w0 = 2048f
    private val inset = oh * 0.05f // 127.9
    private val gap = 40f
    private val clear = 30f

    private fun rowsFor(p: XrBand.Panel?): FloatArray {
        val span = p?.let { XrBand.panelSpan(ow, oh, w0, it) }
        return XrBand.rows(oh, inset, gap, clear, span?.first, span?.second)
    }

    private fun assertClearOfPanel(rows: FloatArray, p: XrBand.Panel) {
        val (top, bottom) = XrBand.panelSpan(ow, oh, w0, p)
        for (y in rows) if (!y.isNaN()) assertTrue("row $y inside panel [$top,$bottom]", y <= top - clear + 0.01f || y >= bottom + clear - 0.01f)
    }

    @Test fun noPanelInfo_keepsOldRows() {
        assertArrayEquals(floatArrayOf(inset, inset + gap, oh - inset, oh - inset - gap), rowsFor(null), 0.01f)
    }

    @Test fun defaultPanel_keepsOldRows() {
        // 기본 창은 오버레이에서 1600px 높이(가운데보다 3% 위) → 위 402px · 아래 556px 여유 → 기본 자리 그대로.
        val p = XrBand.Panel(2048f, 1280f, 0f, 0f)
        assertEquals(402.3f, XrBand.panelSpan(ow, oh, w0, p).first, 0.5f)
        assertArrayEquals(floatArrayOf(inset, inset + gap, oh - inset, oh - inset - gap), rowsFor(p), 0.01f)
    }

    @Test fun tallerPanel_rowsSqueezeThenDrop() {
        // 2048×1800: 오버레이 2250px 높이 → 위 77px · 아래 231px 여유 → 위는 한 줄, 아래는 두 줄(가운데로 당김).
        val p = XrBand.Panel(2048f, 1800f, 0f, 0f)
        val r = rowsFor(p)
        assertTrue(!r[0].isNaN() && r[1].isNaN() && !r[2].isNaN() && !r[3].isNaN())
        assertClearOfPanel(r, p)
        // 2048×2100: 위는 앱 창이 점 창 밖까지, 아래 여유 43px(< 여유 30 + 점 30) → 줄 전부 생략(앱 창 위에 그리지 않음).
        val q = XrBand.Panel(2048f, 2100f, 0f, 0f)
        assertTrue(rowsFor(q).all { it.isNaN() })
    }

    @Test fun movedUp_topDropsBottomKeeps() {
        // 앱 창을 위로 400px(앱 창 px) 옮김 → 위 띠는 사라지고 아래 띠는 넓어진다.
        val p = XrBand.Panel(2048f, 1280f, 0f, -400f)
        val r = rowsFor(p)
        assertTrue(r[0].isNaN() && r[1].isNaN())
        assertEquals(oh - inset, r[2], 0.01f)
        assertClearOfPanel(r, p)
    }

    @Test fun sweep_neverInsidePanel() {
        for (h in listOf(800f, 1280f, 1500f, 1700f, 1850f, 2100f)) for (dy in listOf(-600f, -200f, 0f, 150f, 500f)) {
            val p = XrBand.Panel(2048f, h, 0f, dy)
            assertClearOfPanel(rowsFor(p), p)
        }
    }
}
