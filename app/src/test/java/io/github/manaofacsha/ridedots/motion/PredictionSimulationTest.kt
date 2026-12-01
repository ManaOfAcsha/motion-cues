package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * '센서만으로 예측형 신호를 만들 수 있나' 검토(v0.4.0). 결론: **넣지 않는다**. 이유를 숫자로 남긴다(docs/EFFICACY.md 2-2).
 *
 * 1) 자이로 요레이트가 측방 가속보다 먼저 오나? — 선형 자전거 모델(승용차 [추정] 파라미터)로 조향을 0.3·0.8초에 걸쳐 넣었을 때
 *    측방 가속·요레이트가 각자 최종값의 50% 에 닿는 시각을 비교한다. 승객 자리(무게중심 앞/뒤)도 바꿔 본다.
 *    결과(2026-12-01): 시내 속도(8 m/s)에서는 측방 가속이 오히려 50~185 ms 먼저, 고속(25 m/s)에서만 요레이트가 70~155 ms 먼저.
 *    그런데 고속도로 커브의 요레이트는 1 m/s² 당 0.04 rad/s 로, 손에 든 폰의 손 흔들림 회전(약 0.05~0.2 rad/s [추정])보다 작다.
 *    게다가 측방 가속 = 속도 × 요레이트 라서 속도를 모르면(위치 권한 없음) 크기를 알 수 없다 → 예측형 신호는 넣지 않는다.
 * 2) 필터 지연을 '앞당기는'(위상 앞섬) 보정 — 지연은 줄지만 노면 진동 떨림이 얼마나 커지나.
 */
class PredictionSimulationTest {
    // 중형 승용차 [추정]: 질량 1500 kg, 요 관성 2500 kg·m², 무게중심~앞축 1.2 m, ~뒤축 1.5 m, 코너링 강성 80 kN/rad.
    private val m = 1500.0; private val iz = 2500.0; private val a = 1.2; private val b = 1.5
    private val cf = 80_000.0; private val cr = 80_000.0

    /** 반환: (측방 가속 50% 시각, v·요레이트 50% 시각) 초. x = 승객 위치(무게중심 앞 +, m). */
    private fun rise(v: Double, x: Double, rampSec: Double): Pair<Double, Double> {
        val dt = 0.001; var beta = 0.0; var r = 0.0
        val ay = ArrayList<Double>(); val vr = ArrayList<Double>()
        var t = 0.0
        while (t < 6.0) {
            val delta = 0.02 * (t / rampSec).coerceIn(0.0, 1.0)
            val fyf = cf * (delta - beta - a * r / v)
            val fyr = cr * (-beta + b * r / v)
            val rDot = (a * fyf - b * fyr) / iz
            val betaDot = (fyf + fyr) / (m * v) - r
            ay += v * (betaDot + r) + x * rDot
            vr += v * r
            beta += betaDot * dt; r += rDot * dt; t += dt
        }
        fun t50(s: List<Double>): Double { val f = s.last(); return s.indexOfFirst { it >= 0.5 * f } * dt }
        return Pair(t50(ay), t50(vr))
    }

    @Test fun yawRateDoesNotLeadLateralAcceleration() {
        var bestLead = -1.0
        for (v in listOf(8.0, 15.0, 25.0)) for (x in listOf(0.5, 0.0, -0.6)) for (ramp in listOf(0.3, 0.8)) {
            val (tAy, tR) = rise(v, x, ramp)
            val lead = tAy - tR      // + 면 요레이트가 먼저
            bestLead = maxOf(bestLead, lead)
            println("v=${v}m/s 자리=${x}m 조향${ramp}s: 측방가속 50% ${"%.3f".format(tAy)}s · 요레이트 50% ${"%.3f".format(tR)}s · 앞섬 ${"%.0f".format(lead * 1000)}ms")
        }
        // 시내 속도에서는 요레이트가 먼저 오지 않는다.
        for (x in listOf(0.5, 0.0, -0.6)) for (ramp in listOf(0.3, 0.8)) {
            val (tAy, tR) = rise(8.0, x, ramp)
            assertTrue("시내 속도: 측방 가속이 먼저 또는 같이", tAy - tR < 0.0)
        }
        // 고속에서도 앞섬은 0.2초 미만(점 지연 약 0.14초와 비슷한 크기 — 다 써도 '미리'가 아니라 '덜 늦게' 수준).
        assertTrue("요레이트 최대 앞섬 ${bestLead * 1000} ms", bestLead < 0.2)
        // 그 속도에서 1 m/s² 커브의 요레이트는 손 흔들림 수준보다 작다.
        assertTrue(1.0 / 25.0 <= 0.05)
    }

    /** 1차 저역(fc) 뒤에 위상 앞섬 y = lp + τ·d(lp)/dt 를 붙였을 때: 0.3 Hz 차량 움직임 지연(ms)과 진동 떨림(표준편차). */
    private fun leadTradeoff(tau: Double): Pair<Double, Double> {
        val fs = 50.0; val dt = 1 / fs; val fc = Defaults.CUTOFF_HZ.toDouble()
        val rc = 1 / (2 * PI * fc); val alpha = dt / (rc + dt)
        // (a) 지연: 0.3 Hz 사인(커브·출발·제동 대역)의 출력 위상 지연
        var lp = 0.0; var prev = 0.0; var bestLag = 0.0; var bestCorr = -1e9
        val n = (60 * fs).toInt(); val inp = DoubleArray(n); val out = DoubleArray(n)
        for (i in 0 until n) {
            val u = kotlin.math.sin(2 * PI * 0.3 * i * dt); inp[i] = u
            lp += (u - lp) * alpha
            out[i] = lp + tau * (lp - prev) / dt; prev = lp
        }
        for (lagMs in 0..300 step 5) {
            val k = lagMs / 20.0; var c = 0.0
            for (i in 1000 until n) { val j = i - k.toInt(); c += out[i] * inp[j] }
            if (c > bestCorr) { bestCorr = c; bestLag = lagMs.toDouble() }
        }
        // (b) 떨림: 노면 진동(백색 잡음 0.3 m/s²) 만 넣었을 때 출력 표준편차
        val rnd = Random(1); lp = 0.0; prev = 0.0; var ss = 0.0; var cnt = 0
        for (i in 0 until n) {
            val u = (rnd.nextDouble() * 2 - 1) * 0.3 * sqrt(3.0)
            lp += (u - lp) * alpha
            val y = lp + tau * (lp - prev) / dt; prev = lp
            if (i > 100) { ss += y * y; cnt++ }
        }
        return Pair(bestLag, sqrt(ss / cnt))
    }

    @Test fun phaseLeadCostsJitter() {
        val (lag0, jit0) = leadTradeoff(0.0)
        val (lag1, jit1) = leadTradeoff(1 / (2 * PI * Defaults.CUTOFF_HZ))
        println("위상 앞섬 없음: 지연 ${lag0}ms · 떨림 ${"%.3f".format(jit0)} / 있음: 지연 ${lag1}ms · 떨림 ${"%.3f".format(jit1)} (×${"%.1f".format(jit1 / jit0)})")
        assertTrue("앞섬 보정은 지연을 줄인다", lag1 < lag0)
        // 지연은 수십 ms 줄지만(0.3 Hz 움직임 한 주기 3300 ms 의 2~3%) 정차 중 점 떨림이 크게 늘어난다 → 넣지 않음.
        assertTrue("떨림 증가 ×${jit1 / jit0}", jit1 / jit0 > 2.0)
    }
}
