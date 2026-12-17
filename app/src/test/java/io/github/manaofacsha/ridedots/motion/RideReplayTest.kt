package io.github.manaofacsha.ridedots.motion

import io.github.manaofacsha.ridedots.context.OutsideVisibility
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * v0.17.0: 합성 주행(scripts/gen_replay_csv.py → test/resources/replay/synthetic.csv)을 앱과 같은 계산 경로
 * (CuePipeline → MotionProcessor.lastRide → SeeThroughDetector, 빛 → OutsideVisibility)로 돌린다.
 * scripts/analyze_ride.py 는 이 계산을 파이썬으로 옮긴 것이라, 두 결과가 같아야 한다(같은 숫자를 양쪽에서 확인).
 * 기준값은 XR 에뮬레이터에서 디버그 재생으로 얻은 값(투명화 13.0 · 23.1 · 32.0 · 71.0초, 터널 43.1 → 52.2초).
 */
class RideReplayTest {
    data class Result(val on: List<Double>, val off: List<Double>, val tunnelOn: List<Double>, val tunnelOff: List<Double>, val factorAt: Map<Int, Float>)

    companion object {
        fun replay(lines: List<String>, tz: TimeZone, dayStartEpochMs: Long): Result {
            val pipeline = CuePipeline()
            val st = SeeThroughDetector()
            val vis = OutsideVisibility()
            val on = mutableListOf<Double>(); val off = mutableListOf<Double>()
            val tOn = mutableListOf<Double>(); val tOff = mutableListOf<Double>()
            val factorAt = mutableMapOf<Int, Float>()
            var gyroRate = 0f
            var lastVis = Long.MIN_VALUE
            var idx = 0
            for (l in lines) {
                if (l.isBlank() || l.startsWith("t_ms") || l.startsWith("#")) continue
                val c = l.split(',').map { it.trim().toFloat() }
                val t = c[0].toLong(); val ns = t * 1_000_000L
                val gx = c[7]; val gy = c[8]; val gz = c[9]
                gyroRate = sqrt(gx * gx + gy * gy + gz * gz)
                pipeline.onGyro(gyroRate, t)
                val grav = Vec3(c[4], c[5], c[6]); val lin = Vec3(c[1], c[2], c[3])
                pipeline.onAccel(lin, grav, 0, ns, t)
                val ra = pipeline.processor.lastRide
                if (st.update(ra.lateral, ra.longitudinal, gyroRate, ns, t)) (if (st.active) on else off) += t / 1000.0
                val lux = c.getOrElse(10) { Float.NaN }; val hour = c.getOrElse(11) { -1f }
                if (!lux.isNaN() && idx % 10 == 0 && vis.onLight(lux, ns, t)) (if (vis.tunnel) tOn else tOff) += t / 1000.0
                if (hour >= 0f && (lastVis == Long.MIN_VALUE || t - lastVis >= 100)) {
                    lastVis = t
                    vis.update(dayStartEpochMs + (hour * 3_600_000L).toLong(), tz, t)
                    val b = (t / 10_000L).toInt() * 10
                    if (b !in factorAt) factorAt[b] = vis.factor
                }
                idx++
            }
            return Result(on, off, tOn, tOff, factorAt)
        }
    }

    @Test fun syntheticRide_matchesEmulatorReplay() {
        val lines = javaClass.classLoader!!.getResourceAsStream("replay/synthetic.csv")!!.bufferedReader().readLines()
        val tz = TimeZone.getTimeZone("Asia/Seoul")
        val day = java.util.Calendar.getInstance(tz).apply { clear(); set(2026, 11, 17) }.timeInMillis
        val r = replay(lines, tz, day)
        println("KOTLIN see-through ON=${r.on} OFF=${r.off} tunnel ON=${r.tunnelOn} OFF=${r.tunnelOff} factor=${r.factorAt.toSortedMap()}")
        val expectOn = listOf(13.0, 23.1, 32.0, 71.0)
        assertEquals("trigger count", expectOn.size, r.on.size)
        // 에뮬 재생은 10ms 타이머로 넣어 0.1~0.3초 늦게 찍힌다 → 0.4초 허용
        for ((e, a) in expectOn.zip(r.on)) assertEquals(e, a, 0.4)
        assertEquals(1, r.tunnelOn.size); assertEquals(43.1, r.tunnelOn[0], 0.3)
        assertEquals(1, r.tunnelOff.size); assertEquals(52.2, r.tunnelOff[0], 0.3)
        // 낮(13시) 0, 밤(18시 이후) 1 가까이
        assertEquals(0f, r.factorAt[10] ?: -1f, 0.01f)
        assert((r.factorAt[80] ?: 0f) > 0.5f) { "factor at 80s = ${r.factorAt[80]}" }
        assert(r.on.none { abs(it - 43.0) < 8 }) { "no see-through in tunnel / straight" }
    }
}
