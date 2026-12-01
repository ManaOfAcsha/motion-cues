package io.github.manaofacsha.ridedots.settings

import io.github.manaofacsha.ridedots.motion.Defaults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    @Test fun allPresetsWithinSliderRanges() {
        for (p in Presets.ALL) {
            assertTrue(p.id, p.dotSizeDp in Presets.SIZE_RANGE)
            assertTrue(p.id, p.dotCount in Presets.COUNT_RANGE)
            assertTrue(p.id, p.opacityPct in Presets.OPACITY_RANGE)
            assertTrue(p.id, p.sensitivityPct in Presets.SENS_RANGE)
            assertTrue(p.id, p.cutoffDeciHz in Presets.CUTOFF_RANGE)
        }
    }

    @Test fun idsUniqueAndDistinctValues() {
        assertEquals(Presets.ALL.size, Presets.ALL.map { it.id }.toSet().size)
        // 값이 같은 프리셋이 둘이면 화면에서 어느 것이 선택됐는지 구분할 수 없다.
        val keys = Presets.ALL.map { listOf(it.dotSizeDp, it.dotCount, it.opacityPct, it.sensitivityPct, it.autoHide, it.cutoffDeciHz) }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun matchRoundTrip() {
        for (p in Presets.ALL) {
            assertEquals(p.id, Presets.match(p.dotSizeDp, p.dotCount, p.opacityPct, p.sensitivityPct, p.autoHide, p.cutoffDeciHz))
        }
        val d = Presets.DEFAULT
        assertEquals(Presets.CUSTOM, Presets.match(d.dotSizeDp + 1, d.dotCount, d.opacityPct, d.sensitivityPct, d.autoHide, d.cutoffDeciHz))
    }

    @Test fun defaultPresetMatchesRecommendedDefaults() {
        val d = Presets.DEFAULT
        assertEquals("default", d.id)
        assertEquals(8, d.dotSizeDp)
        assertEquals(8, d.dotCount)
        assertEquals(70, d.opacityPct)
        assertEquals(100, d.sensitivityPct)
        assertTrue(d.autoHide)
        assertEquals((Defaults.CUTOFF_HZ * 10).toInt(), d.cutoffDeciHz)
    }
}
