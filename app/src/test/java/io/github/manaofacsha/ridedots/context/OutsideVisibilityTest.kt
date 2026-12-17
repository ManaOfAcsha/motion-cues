package io.github.manaofacsha.ridedots.context

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.math.abs

/** v0.16.0 밤·터널에 맞추기: 태양 계산·터널 판정(히스테리시스·그늘 무시)·근접 가림·부드러운 변화. */
class OutsideVisibilityTest {
    @Test fun solarElevationSeoulNoonAndMidnight() {
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        val cal = java.util.Calendar.getInstance(tz).apply { set(2026, 11, 17, 12, 30, 0) }
        val noon = Solar.elevationDeg(cal.timeInMillis, tz)
        assertTrue("서울 12월 정오 해 높이 약 29°: $noon", noon in 25.0..33.0)
        cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
        assertTrue(Solar.elevationDeg(cal.timeInMillis, tz) < -40.0)
        assertEquals(0f, OutsideVisibility.nightFactor(10.0), 0f)
        assertEquals(1f, OutsideVisibility.nightFactor(-10.0), 0f)
        val mid = OutsideVisibility.nightFactor(-2.5)
        assertTrue(mid in 0.3f..0.7f)
    }

    /** 터널: 10초 동안 어두우면 1번 켜지고, 0.8초 그늘은 무시, 밝아지면 꺼진다. 값은 천천히(튀지 않게) 바뀐다. */
    @Test fun tunnelDetectionWithHysteresisAndSmoothFactor() {
        val v = OutsideVisibility()
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        val cal = java.util.Calendar.getInstance(tz).apply { set(2026, 11, 17, 13, 0, 0) }
        var maxStep = 0f
        var prev = Float.NaN
        for (i in 0 until 60 * 10) { // 10 Hz, 60초
            val t = i / 10.0
            val lux = when { t in 20.0..20.8 -> 2000f; t in 30.0..40.0 -> 40f; else -> 20000f }
            val ms = (t * 1000).toLong()
            v.onLight(lux, ms * 1_000_000, ms)
            v.update(cal.timeInMillis + ms, tz, ms)
            if (!prev.isNaN()) maxStep = maxOf(maxStep, abs(v.factor - prev))
            prev = v.factor
            if (t in 21.0..29.0) assertFalse("그늘에 터널로 오인 t=$t", v.tunnel)
            if (t in 34.0..40.0) assertTrue("터널 안인데 꺼짐 t=$t", v.tunnel)
        }
        assertEquals(1, v.tunnelCount)
        assertFalse(v.tunnel)
        assertTrue("0.1초에 ${maxStep} 만큼 튐", maxStep < 0.05f)
    }

    /** 해질녘처럼 수십 초~수십 분에 걸쳐 서서히 어두워지는 것은 터널이 아니다. */
    @Test fun slowDuskIsNotTunnel() {
        val v = OutsideVisibility()
        for (i in 0 until 20 * 60 * 10) { // 10 Hz, 20분 동안 20000 → 5 lux
            val k = i / (20.0 * 60 * 10)
            val lux = Math.exp(Math.log(20000.0) + (Math.log(5.0) - Math.log(20000.0)) * k).toFloat()
            val ms = i * 100L
            v.onLight(lux, ms * 1_000_000, ms)
        }
        assertEquals(0, v.tunnelCount)
    }

    /** 밤 정도는 해 높이에 따라 끊김 없이 바뀐다(1° 마다 변화 < 0.15). */
    @Test fun nightFactorIsContinuous() {
        var prev = OutsideVisibility.nightFactor(10.0)
        var e = 10.0
        while (e > -15.0) { e -= 0.5; val n = OutsideVisibility.nightFactor(e); assertTrue(abs(n - prev) < 0.08f); prev = n }
    }

    /** 근접 센서가 가려짐(주머니)이면 밝기 급감을 무시한다. */
    @Test fun coveredSensorIgnoresDarkness() {
        val v = OutsideVisibility()
        for (i in 0 until 100) { val ms = i * 100L; v.onLight(20000f, ms * 1_000_000, ms) }
        v.onProximity(true)
        for (i in 100 until 300) { val ms = i * 100L; v.onLight(5f, ms * 1_000_000, ms) }
        assertFalse(v.tunnel)
    }
}
