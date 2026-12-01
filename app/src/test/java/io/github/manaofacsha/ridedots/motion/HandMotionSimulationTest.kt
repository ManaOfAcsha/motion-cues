package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * '멀미 점이 좀만 움직여도 바로 사라진다'(회장 제보 2026-12-01) 회귀 시뮬레이션.
 * v0.3.1 은 자이로 1.2 rad/s 를 한 번만 넘어도 점 진하기를 0 으로 내렸다.
 *
 * 손 회전 모델 [추정]: 손목(회전 중심)에서 폰 중심까지 r = 0.2 m, 회전 속도는 종 모양 ω(t) = W·sin²(πt/D).
 * 가짜 가속 = 접선 r·dω/dt(좌우) + 원심 r·ω²(앞뒤). 자이로·가속 모두 50 Hz.
 */
class HandMotionSimulationTest {
    private val up = Vec3(0f, 0.7071f, 0.7071f)
    private val grav = up * 9.81f
    private val forward = Vec3(0f, 0.7071f, -0.7071f)
    private val right = Vec3.X
    private val r = 0.2f

    private class Sim(val p: CuePipeline, seed: Int) {
        val rnd = Random(seed)
        var tNs = 1_000_000_000L
        var nowMs = 10_000L
        var frame = p.last
        fun noise(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
    }

    /** gyro(s), lat(s), lon(s) 로 sec 동안 50 Hz 진행. */
    private fun Sim.run(
        sec: Float, gyro: (Float) -> Float = { 0.05f }, lat: (Float) -> Float = { 0f }, lon: (Float) -> Float = { 0f },
        vib: Float = 0.05f, each: (Float, CueFrame) -> Unit = { _, _ -> },
    ) {
        var s = 0f
        while (s < sec) {
            val a = right * (lat(s) + noise(vib)) + forward * (lon(s) + noise(vib)) + up * noise(vib)
            p.onGyro(abs(gyro(s)) + abs(noise(0.03f)), nowMs)
            frame = p.onAccel(a, grav, 0, tNs, nowMs)
            each(s, frame)
            tNs += 20_000_000L; nowMs += 20; s += 0.02f
        }
    }

    /** 폰 한 번 기울이기: 최대 회전 W rad/s, 걸린 시간 D 초. 차량 가속 baseLat·baseLon 은 그대로 이어진다. */
    private fun Sim.tilt(
        w: Float, d: Float, baseLat: Float = 0f, baseLon: Float = 0f, each: (Float, CueFrame) -> Unit,
    ) {
        val k = PI.toFloat() / d
        run(d + 0.6f,
            gyro = { s -> if (s < d) w * sin(k * s).let { it * it } else 0f },
            lat = { s -> baseLat + if (s < d) r * w * k * sin(2f * k * s) else 0f },   // r·dω/dt
            lon = { s -> baseLon + if (s < d) r * (w * sin(k * s).let { it * it }).let { it * it } else 0f },
            each = each)
    }

    // (a) 살짝 기울이기·자세 바꾸기 동안 점이 사라지지 않아야 한다.
    @Test fun smallTiltsDoNotHideDots() {
        for ((w, d) in listOf(0.5f to 0.6f, 1.0f to 0.4f, 1.5f to 0.3f, 2.0f to 0.25f, 2.0f to 0.8f, 1.2f to 1.5f)) {
            // 주행 중(점 또렷): 1.2 m/s² 커브
            val sim = Sim(CuePipeline(), 11)
            sim.run(5f, lat = { 1.2f })
            val before = sim.frame.fade
            assertTrue("주행 중 점 또렷 ($before)", before > 0.95f)
            var minFade = 1f
            sim.tilt(w, d, baseLat = 1.2f) { _, f -> minFade = min(minFade, f.fade) }
            assertTrue("기울이기 W=$w D=$d: 진하기가 떨어지면 안 됨 (최저 $minFade)", minFade > 0.95f)

            // 정차 '쉼'(옅게) 중: 쉼 진하기 그대로, 쉼이 풀려 깜빡이지도 않게
            val rest = Sim(CuePipeline().apply { autoHideEnabled = false }, 12)
            rest.run(10f)
            assertTrue(rest.frame.resting)
            var lo = 1f; var hi = 0f
            rest.tilt(w, d) { _, f -> lo = min(lo, f.fade); hi = max(hi, f.fade) }
            assertTrue("쉼 중 기울이기 W=$w D=$d: 진하기가 떨어지면 안 됨 ($lo)", lo > 0.45f)
            // 빠르고 짧은 기울이기(기준을 넉넉히 넘고 0.3초 이하)는 가짜 가속을 버리므로 '쉼'이 풀리지도 않아야 한다.
            // 느린 기울이기는 회전이 기준에 닿기 전 가짜 가속이 들어와 잠깐 또렷해질 수 있다(숨김은 아님) — 한계로 기록.
            if (w > 1.2f && d <= 0.3f) assertTrue("쉼 중 기울이기 W=$w D=$d: 쉼 유지 ($hi)", hi < 0.55f)
        }
    }

    // v0.3.1 동작 재현: 같은 상황에서 옛 방식(진하기 × 억제 계수)은 점이 사라졌다는 것을 확인(테스트의 의미 확인용).
    @Test fun oldBehaviourWouldHaveHidden() {
        val sim = Sim(CuePipeline(), 13)
        sim.run(5f, lat = { 1.2f })
        var minOld = 1f
        // 옛 HandMotionGuard: 1.2 rad/s 한 번 → 500 ms 유지 + 300 ms 램프로 gain 0
        var lastFast = Long.MIN_VALUE / 2; var gain = 1f; var lastMs = sim.nowMs
        sim.tilt(1.5f, 0.3f, baseLat = 1.2f) { s, f ->
            val k = PI.toFloat() / 0.3f
            val rate = if (s < 0.3f) 1.5f * sin(k * s).let { it * it } else 0f
            if (rate >= 1.2f) lastFast = sim.nowMs
            val target = if (sim.nowMs - lastFast <= 500) 0f else 1f
            val step = (sim.nowMs - lastMs) / 300f; lastMs = sim.nowMs
            gain = if (target > gain) min(target, gain + step) else max(target, gain - step)
            minOld = min(minOld, f.fade * gain)
        }
        assertTrue("옛 방식이면 점이 사라졌어야 함 ($minOld)", minOld < 0.05f)
    }

    // (b) 폰을 크게 흔들 때 점이 튀지 않아야 한다(흔들기 3초, 좌우 회전 ±3 rad/s 2 Hz, 시작은 0.25초에 걸쳐 커짐).
    @Test fun bigShakeDoesNotJerkDots() {
        fun shake(p: CuePipeline): Triple<Float, Float, Float> {
            val sim = Sim(p, 21)
            sim.run(5f, lat = { 0.6f })                       // 약한 커브 중
            val base = sim.frame.offX
            var maxDev = 0f; var minFade = 1f; var maxStep = 0f; var prev = base
            val f = 2f; val w = 3f; val om = 2f * PI.toFloat() * f
            fun env(s: Float) = if (s < 0.25f) sin(PI.toFloat() / 2f * s / 0.25f).let { it * it } else if (s > 2.75f) sin(PI.toFloat() / 2f * (3f - s) / 0.25f).let { it * it } else 1f
            var prevW = 0f
            sim.run(3.6f,
                gyro = { s -> if (s < 3f) w * env(s) * sin(om * s) else 0f },
                lat = { s ->
                    val ws = if (s < 3f) w * env(s) * sin(om * s) else 0f
                    val alpha = (ws - prevW) / 0.02f; prevW = ws
                    0.6f + r * alpha
                },
                lon = { s -> val ws = if (s < 3f) w * env(s) * sin(om * s) else 0f; r * ws * ws },
            ) { _, fr ->
                // '튐' = 한 프레임 사이 급변, 또는 흔들기 전보다 바깥으로 밀려남. (가운데로 천천히 돌아오는 건 의도된 동작)
                maxStep = max(maxStep, abs(fr.offX - prev)); prev = fr.offX
                maxDev = max(maxDev, abs(fr.offX) - abs(base))
                minFade = min(minFade, fr.fade)
            }
            return Triple(maxDev, maxStep, minFade)
        }
        val (dev, step, fade) = shake(CuePipeline())
        val (devNoGuard, stepNoGuard, _) = shake(CuePipeline().apply { hasGyro = false })
        println("흔들기: 바깥 밀림 $dev·프레임 급변 $step (자이로 없으면 $devNoGuard·$stepNoGuard), 최저 진하기 $fade")
        assertTrue("자이로 없으면 크게 튀어야 테스트가 의미 있음 ($devNoGuard)", devNoGuard > 0.5f && stepNoGuard > 0.1f)
        assertTrue("흔들어도 점이 바깥으로 튀지 않아야 함 ($dev)", dev < 0.05f)
        // 0.05 = 흔들기가 끝난 뒤 실제 커브(0.6 m/s²)를 다시 따라갈 때 저역 필터의 보통 한 프레임 이동 정도.
        assertTrue("흔들어도 점이 급변하지 않아야 함 ($step)", step < 0.05f)
        assertTrue("흔드는 동안에도 점은 보여야 함 ($fade)", fade > 0.95f)
    }

    // 손으로 오래 만지작거리면 점이 천천히 가운데로 — 갑자기 튀지 않게. 끝나면 다시 차 움직임을 따라간다.
    @Test fun longHandlingRelaxesSmoothlyThenResumes() {
        val sim = Sim(CuePipeline(), 31)
        sim.run(5f, lat = { 1.5f })
        val start = sim.frame.offX
        assertTrue(start < -0.4f)
        var maxStep = 0f; var prev = start; var moving = 0; var n = 0
        sim.run(4f, gyro = { s -> 1.8f + 0.5f * sin(7f * s) }, lat = { s -> 1.5f + 3f * sin(9f * s) }, vib = 1f) { _, f ->
            maxStep = max(maxStep, abs(f.offX - prev)); prev = f.offX; n++; if (f.handMoving) moving++
        }
        assertTrue("가운데로 천천히 (한 프레임 최대 $maxStep)", maxStep < 0.03f)
        assertTrue("4초 뒤 가운데 쪽 (${sim.frame.offX})", abs(sim.frame.offX) < abs(start) * 0.2f)
        assertTrue("손 움직임으로 확정 ($moving/$n)", moving.toFloat() / n > 0.9f)
        assertTrue(sim.frame.fade > 0.95f)
        sim.run(3f, lat = { 1.5f })
        assertEquals("끝나면 다시 따라감", start, sim.frame.offX, 0.05f)
        assertTrue(!sim.frame.handMoving && !sim.frame.handHold)
    }

    // 자동 숨김 상태는 손 움직임으로 바뀌지 않는다: 숨김 중 폰을 집어 들어도 점이 '움직임'으로 켜지지 않고,
    // 보이는 중에는 손 움직임이 자동 숨김 시계를 앞당기지도 않는다.
    @Test fun autoHideAndRestingUnaffectedByHand() {
        val hidden = Sim(CuePipeline(), 41)
        hidden.run(40f)                                    // 30초 넘게 조용 → 숨김
        assertEquals(0f, hidden.frame.fade, 0.01f)
        var maxFade = 0f
        hidden.run(2f, gyro = { 2.5f }, lat = { s -> 4f * sin(10f * s) }, lon = { 2f }) { _, f -> maxFade = max(maxFade, f.fade) }
        assertTrue("숨김 중 폰을 집어도 켜지지 않음 ($maxFade)", maxFade < 0.05f)

        val moving = Sim(CuePipeline(), 42)
        moving.run(5f, lat = { 1.2f })
        assertTrue(!moving.frame.resting)
        var restedDuring = false
        moving.run(4f, gyro = { 2f }, lat = { 1.2f }) { _, f -> if (f.resting) restedDuring = true }
        assertTrue("주행 중 손 움직임으로 '쉼'(옅게)이 되면 안 됨", !restedDuring)
    }
}
