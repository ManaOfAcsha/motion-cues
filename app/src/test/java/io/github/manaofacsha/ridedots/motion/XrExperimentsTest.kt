package io.github.manaofacsha.ridedots.motion

import io.github.manaofacsha.ridedots.context.OutsideVisibility
import io.github.manaofacsha.ridedots.context.Solar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** 2026-12-17 XR 시제품 실험 기능(자동 투명화·지구 고정 수평선·밤/터널) 시뮬레이션 검사. */
class XrExperimentsTest {
    private fun env(t: Double, a: Double, b: Double, ramp: Double = 1.0): Double {
        if (t < a || t > b) return 0.0
        val k = minOf(1.0, (t - a) / ramp, (b - t) / ramp)
        return sin(k * PI / 2).let { it * it }
    }

    /** 합성 주행(gen_replay_csv.py 와 같은 구간): 직진·가속에서는 0번, 커브 2·제동 1·밤 커브 1 = 4번만 켜져야 한다. */
    @Test fun seeThroughFiresOnlyOnCurvesAndBraking() {
        val d = SeeThroughDetector()
        val rnd = java.util.Random(3)
        val onAt = mutableListOf<Double>()
        for (i in 0 until 88 * 50) {
            val t = i / 50.0
            val lat = -3.0 * env(t, 12.0, 18.0) + 3.0 * env(t, 22.0, 28.0) - 3.0 * env(t, 70.0, 76.0) + rnd.nextGaussian() * 0.3
            val lon = 1.5 * env(t, 5.0, 8.0) - 4.0 * env(t, 31.0, 35.0, 0.6) + rnd.nextGaussian() * 0.3
            val yaw = 0.25 * (env(t, 12.0, 18.0) + env(t, 22.0, 28.0) + env(t, 70.0, 76.0)) + rnd.nextGaussian() * 0.02
            val was = d.active
            d.update(lat.toFloat(), lon.toFloat(), yaw.toFloat(), (t * 1e9).toLong(), (t * 1000).toLong())
            if (d.active && !was) onAt += t
        }
        assertEquals("켜진 시각 $onAt", 4, d.triggerCount)
        val windows = listOf(12.0 to 18.0, 22.0 to 28.0, 31.0 to 35.0, 70.0 to 76.0)
        for (t in onAt) assertTrue("구간 밖에서 켜짐 t=$t", windows.any { t in it.first..it.second })
    }

    @Test fun seeThroughFadesWithin300msAndHoldsMinimum() {
        val d = SeeThroughDetector()
        var t = 0L
        fun step(lat: Float) { t += 20; d.update(lat, 0f, 0f, t * 1_000_000, t) }
        repeat(50) { step(0f) }
        repeat(30) { step(4f) } // 강한 커브(0.6초)
        assertTrue(d.active)
        val onMs = t
        // 바로 조용해져도 최소 유지 시간(1.5초)은 켜져 있다
        repeat(40) { step(0f) }
        assertTrue("최소 유지 전에 꺼짐", d.active)
        repeat(100) { step(0f) }
        assertFalse(d.active)
        assertTrue(t - onMs >= 1500)
        assertEquals(0f, d.level, 0.01f)
        // 페이드: 켜진 뒤 300ms 면 95% 이상
        val d2 = SeeThroughDetector(smoothTauSec = 0.01f)
        var t2 = 0L
        d2.update(0f, 0f, 0f, 1, 0)
        while (!d2.active) { t2 += 20; d2.update(5f, 0f, 0f, t2 * 1_000_000, t2) }
        val start = t2
        while (t2 - start < 300) { t2 += 20; d2.update(5f, 0f, 0f, t2 * 1_000_000, t2) }
        assertTrue("300ms 뒤 level=${d2.level}", d2.level >= 0.95f)
    }

    /** 지구 고정: 화면이 시계 방향으로 돌면 선 오른쪽이 올라가고, 하늘을 보면 선이 내려간다. */
    @Test fun horizonLineIsEarthFixed() {
        val h = 2000f
        val p0 = HorizonLine.place(h, 0f, 0f, 2100f)
        assertEquals(1000f, p0.cy, 0.01f)
        val up = HorizonLine.place(h, 0f, 0.1f, 2100f)
        assertTrue(up.cy > p0.cy)
        val roll = 0.1f
        val yRight = Horizon.yAt(1500f, 1000f, 1000f, roll)
        assertTrue("오른쪽이 올라가야(y 작아짐)", yRight < 1000f)
        // 화면 밖으로 나가지 않음
        assertEquals(h * 0.95f, HorizonLine.place(h, 0f, 2f, 2100f).cy, 0.01f)
    }

    /** 지구 고정 수평선용 중력은 차량 가속에 흔들리지 않아야 한다: 중력 센서 값이 같으면 선형 가속이 커도 선은 그대로. */
    @Test fun horizonTrackerIgnoresLinearAcceleration() {
        val tr = HorizonTracker(smoothTauSec = 0.25f)
        val g = Vec3(0f, 9.81f, 0f)
        var ns = 0L
        repeat(200) { ns += 20_000_000; tr.update(g, 0, ns) }
        assertEquals(0f, tr.roll, 1e-4f); assertEquals(0f, tr.pitchAbs, 1e-4f)
        // 짧은 잡음(0.1초 동안 2° 튐)은 0.25초 부드럽게 하기로 1° 안쪽으로 줄어든다
        val r = (2.0 * PI / 180).toFloat()
        repeat(5) { ns += 20_000_000; tr.update(Vec3(-sin(r) * 9.81f, 9.81f, 0f), 0, ns) }
        assertTrue(abs(tr.roll) < (1.0 * PI / 180).toFloat())
    }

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

    /** 근접 센서가 가려짐(주머니)이면 밝기 급감을 무시한다. */
    @Test fun coveredSensorIgnoresDarkness() {
        val v = OutsideVisibility()
        for (i in 0 until 100) { val ms = i * 100L; v.onLight(20000f, ms * 1_000_000, ms) }
        v.onProximity(true)
        for (i in 100 until 300) { val ms = i * 100L; v.onLight(5f, ms * 1_000_000, ms) }
        assertFalse(v.tunnel)
    }
}
