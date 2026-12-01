package io.github.manaofacsha.ridedots.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

/** 연구용 흔들림 요약: 0.1~0.5 Hz 대역 MSDV, 0.1 Hz 아래 에너지, 폰 기울기 중앙값. */
class ResearchMetricsTest {
    /** 50 Hz 샘플로 [sec]초 동안 좌우 사인파 */
    private fun run(freq: Double, amp: Double, sec: Int, lon: Boolean = false): ResearchMetrics {
        val m = ResearchMetrics()
        val dtNs = 20_000_000L
        for (i in 0 until sec * 50) {
            val t = i * 0.02
            val a = (amp * sin(2 * PI * freq * t)).toFloat()
            if (lon) m.add(0f, a, i * dtNs) else m.add(a, 0f, i * dtNs)
        }
        return m
    }

    @Test fun passBandMatchesTheory() {
        val m = run(0.25, 1.0, 600)
        // 통과 대역 사인파: MSDV = A/√2 × √T = 0.707 × 24.5 ≈ 17.3 (필터 이득 ≈ 1, 시작 과도 응답 감안 ±10%)
        val expect = 1.0 / sqrt(2.0) * sqrt(600.0)
        assertEquals(expect, m.msdvLat!!, expect * 0.1)
        assertEquals(0.0, m.msdvLon!!, 0.01)
    }

    @Test fun fastShakingIsMostlyFiltered() {
        val slow = run(0.25, 1.0, 300).msdvLat!!
        val fast = run(3.0, 1.0, 300).msdvLat!!
        assertTrue("3 Hz 는 0.25 Hz 보다 훨씬 작아야 ($fast vs $slow)", fast < slow * 0.1)
    }

    @Test fun verySlowGoesToLowFrequencyEnergy() {
        val vs = run(0.02, 1.0, 600, lon = true)
        val band = run(0.25, 1.0, 600, lon = true)
        assertTrue(vs.lowFreqEnergy!! > band.lowFreqEnergy!! * 5)
        assertTrue(vs.msdvLon!! < band.msdvLon!! * 0.3)
    }

    @Test fun tooShortGivesNothing() {
        val m = run(0.25, 1.0, 20)
        assertNull(m.msdvLat); assertNull(m.lowFreqEnergy)
    }

    @Test fun gapsAreNotCounted() {
        val m = ResearchMetrics()
        for (i in 0 until 50 * 60) m.add(0.1f, 0f, i * 20_000_000L)
        val base = 60L * 1_000_000_000L
        for (i in 0 until 50 * 60) m.add(0.1f, 0f, base + 300L * 1_000_000_000L + i * 20_000_000L) // 5분 빈 뒤
        assertEquals(120.0, m.measuredSec, 1.5)
    }

    @Test fun pitchMedian() {
        val m = ResearchMetrics()
        var t = 0L
        repeat(30) { m.addGravity(0f, 6.93f, 6.93f, t); t += 600_000_000L }  // 45°
        repeat(10) { m.addGravity(0f, 0f, 9.81f, t); t += 600_000_000L }     // 0° (눕힘)
        assertEquals(45.0, m.pitchMedian!!.toDouble(), 1.0)
        val few = ResearchMetrics(); few.addGravity(0f, 0f, 9.8f, 0)
        assertNull(few.pitchMedian)
    }
}
