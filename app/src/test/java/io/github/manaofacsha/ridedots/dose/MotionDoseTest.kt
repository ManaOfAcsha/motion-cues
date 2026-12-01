package io.github.manaofacsha.ridedots.dose

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt

class MotionDoseTest {
    private val fs = MotionDose.FS

    @Test fun weightingShapeMatchesDonohewGriffin() {
        val w = Wh.chain(fs)
        fun g(f: Double) = Wh.gain(w, f, fs)
        // 0.0315~0.25 Hz 평탄(꺾이는 곳은 버터워스라 -3 dB)
        assertEquals(1.0, g(0.1), 0.05)
        assertEquals(1 / sqrt(2.0), g(0.25), 0.03)
        // 0.25 Hz 위로 옥타브당 약 12 dB(1/4) 감소
        val ratio = g(1.0) / g(0.5)
        assertEquals(0.25, ratio, 0.06)
        // 1 Hz 이상의 손떨림·노면 진동은 거의 무시
        assertTrue(g(2.0) < 0.02)
        // 아주 느린 드리프트(0.005 Hz)도 무시
        assertTrue(g(0.005) < 0.05)
    }

    /** 50 Hz 샘플로 주파수 f, 진폭 a 의 좌우 흔들림을 T 초 넣는다. */
    private fun ride(d: MotionDose, f: Double, a: Double, sec: Double, startNs: Long = 0L, lon: Double = 0.0): Long {
        val n = (sec * 50).toInt()
        var t = startNs
        for (i in 0 until n) {
            val s = sin(2 * PI * f * i / 50.0)
            d.add((a * s).toFloat(), (lon * s).toFloat(), t)
            t += 20_000_000L
        }
        return t
    }

    @Test fun sinusoidDoseMatchesTheory() {
        // 0.2 Hz, 진폭 1 m/s², 20분: MSDV = (a/√2)·|W(0.2)|·√T
        val d = MotionDose()
        ride(d, 0.2, 1.0, 1200.0)
        val expected = (1.0 / sqrt(2.0)) * Wh.gain(Wh.chain(fs), 0.2, fs) * sqrt(1200.0)
        assertEquals(expected, d.dose, expected * 0.05)
        assertEquals(1200.0, d.measuredSec, 1.0)
    }

    @Test fun doseGrowsWithSqrtTime() {
        val a = MotionDose(); ride(a, 0.2, 1.0, 600.0)
        val b = MotionDose(); ride(b, 0.2, 1.0, 2400.0)
        assertEquals(2.0, b.dose / a.dose, 0.1)
    }

    @Test fun handShakeAndVibrationBarelyCount() {
        // 3 Hz 진동(노면·손떨림)은 같은 세기라도 0.2 Hz 커브보다 훨씬 적게 쌓인다
        val slow = MotionDose(); ride(slow, 0.2, 1.0, 600.0)
        val fast = MotionDose(); ride(fast, 3.0, 1.0, 600.0)
        assertTrue("fast=${fast.dose} slow=${slow.dose}", fast.dose < slow.dose * 0.03)
    }

    @Test fun bothHorizontalAxesAdd() {
        val one = MotionDose(); ride(one, 0.2, 1.0, 600.0)
        val two = MotionDose(); ride(two, 0.2, 1.0, 600.0, lon = 1.0)
        assertEquals(sqrt(2.0), two.dose / one.dose, 0.05)
    }

    @Test fun gapsAreNotMeasured() {
        val d = MotionDose()
        val t = ride(d, 0.2, 1.0, 300.0)
        // 화면 꺼짐 10분 뒤 다시 5분
        ride(d, 0.2, 1.0, 300.0, startNs = t + 600_000_000_000L)
        assertEquals(600.0, d.measuredSec, 2.0)
    }

    @Test fun etaToTarget() {
        val d = MotionDose()
        assertNull(d.secondsTo(10.0))
        ride(d, 0.2, 1.0, 600.0)
        val now = d.dose
        val eta = d.secondsTo(now * sqrt(2.0)) // 노출량 √2 배 = 시간 2배 → 약 600초 더
        assertNotNull(eta)
        assertEquals(600.0, eta!!, 60.0)
        assertEquals(0.0, d.secondsTo(now * 0.5)!!, 0.0)
    }

    @Test fun stillRideHasNoEta() {
        val d = MotionDose()
        ride(d, 0.2, 0.0, 600.0)
        assertNull(d.secondsTo(5.0))
        assertEquals(0.0, d.dose, 1e-9)
    }

    /**
     * 현실적인 시내 주행 30분(무작위 커브·출발·제동 0.1~0.3 Hz, 1~3 m/s² + 손떨림·노면 3~8 Hz):
     * 노출량이 문헌의 실주행 수평 MSDV 범위(대략 수~수십 m/s^1.5, Lee 등 2025 · Griffin & Newman 2004)에 드는지,
     * 그리고 같은 사람(시작점 일정)이라면 미리 알림이 실제 불편 전에 오는지 확인한다.
     */
    @Test fun realisticRideAndWarningComesFirst() {
        val rnd = java.util.Random(7)
        fun drive(min: Double, intensity: Double): MotionDose {
            val d = MotionDose()
            var t = 0L
            var phase = 0.0
            var f = 0.2; var amp = 2.0; var nextChange = 0
            val n = (min * 60 * 50).toInt()
            for (i in 0 until n) {
                if (i >= nextChange) {
                    f = 0.1 + rnd.nextDouble() * 0.2
                    amp = intensity * (0.5 + rnd.nextDouble())
                    nextChange = i + (50 * (5 + rnd.nextInt(20)))
                }
                phase += 2 * PI * f / 50.0
                val lat = amp * sin(phase) + 0.5 * sin(2 * PI * (3 + rnd.nextDouble() * 5) * i / 50.0)
                val lon = 0.4 * amp * sin(phase * 0.7) + 0.3 * rnd.nextGaussian()
                d.add(lat.toFloat(), lon.toFloat(), t)
                t += 20_000_000L
            }
            return d
        }
        val city = drive(30.0, 1.5)
        assertTrue("dose=${city.dose}", city.dose in 5.0..60.0)
        val highway = drive(30.0, 0.3)
        assertTrue("highway ${highway.dose} < city ${city.dose}", highway.dose < city.dose * 0.4)

        // 같은 사람: 시작점이 노출량 20 근처(±10%)라고 하자. 과거 4번 기록 → 다음 탑승의 미리 알림은 시작점보다 먼저.
        val past = listOf(19.0, 21.0, 20.0, 22.0).mapIndexed { i, o ->
            OnsetModel.Ride("p$i", i.toLong(), 1800.0, o, o, 900.0, null, null)
        }
        val p = OnsetModel.profile(past)
        val warn = p.warnDose!!
        assertTrue("warn=$warn", warn < 19.0 * 0.9)
        // 시간으로 환산(노출량 ∝ √시간): 시작점의 (warn/onset)² 지점 → 몇 분 먼저인가
        val leadFraction = 1 - (warn / 20.0) * (warn / 20.0)
        assertTrue("lead=$leadFraction", leadFraction > 0.25)
    }
}
