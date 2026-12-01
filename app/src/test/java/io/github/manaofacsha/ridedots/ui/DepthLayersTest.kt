package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DepthLayersTest {
    @Test fun uniform_is_unchanged() {
        for (c in 0..1) assertEquals(DepthLayers.UNIFORM, DepthLayers.layer(c, false))
        assertEquals(24f, DepthLayers.shiftPx(1f, 24f, DepthLayers.UNIFORM), 1e-6f)
        assertEquals(8f, DepthLayers.sizeDp(8, DepthLayers.UNIFORM, 16f), 1e-6f)
    }

    @Test fun parallax_far_moves_half_and_near_no_more_than_uniform() {
        val near = DepthLayers.layer(0, true); val far = DepthLayers.layer(1, true)
        val shiftNear = DepthLayers.shiftPx(0.7f, 24f, near)
        val shiftFar = DepthLayers.shiftPx(0.7f, 24f, far)
        assertEquals(0.7f * 24f, shiftNear, 1e-5f)             // 가까운 층 = 균일과 같은 상한
        assertEquals(shiftNear / DepthLayers.FAR_DISTANCE, shiftFar, 1e-5f) // 거리 2배 → 이동 1/2
        // 크기도 같은 비율(원근)
        assertEquals(DepthLayers.FAR_DISTANCE, near.sizeScale / far.sizeScale, 1e-5f)
        assertTrue(far.alphaScale < near.alphaScale)
    }

    @Test fun sizes_are_clamped_inside_strip() {
        val near = DepthLayers.layer(0, true); val far = DepthLayers.layer(1, true)
        assertEquals(16f, DepthLayers.sizeDp(16, near, 16f), 1e-6f)
        assertEquals(DepthLayers.MIN_DP, DepthLayers.sizeDp(4, far, 16f), 1e-6f)
        assertEquals(10f, DepthLayers.sizeDp(8, near, 16f), 1e-6f)
        assertEquals(5f, DepthLayers.sizeDp(8, far, 16f), 1e-6f)
    }
}
