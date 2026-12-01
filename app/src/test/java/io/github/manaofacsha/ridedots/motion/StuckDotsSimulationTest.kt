package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

/**
 * '시간이 지나면 점이 고정돼 안 움직인다'(2026-12-01 실기기 제보) 재현·회귀 시뮬레이션.
 * 합성 센서 데이터(50 Hz)로 2시간 주행: 정차·출발·제동·커브·고속도로 진동·과속방지턱·완만한 긴 커브,
 * 화면 꺼짐/켜짐 반복, 센서 공백, 타임스탬프 점프. 출발할 때마다 점이 반응하는지, 멈추면 제자리로 오는지 본다.
 *
 * v0.2.1 코드에서는 '완만하게 커지는 긴 커브 → 정차' 뒤 영점이 0.5 에 갇혀 점이 약 17% 치우친 채 고정되고
 * 자동 숨김도 되지 않았다(아래 gentleRampThenStop 이 실패했음).
 */
class StuckDotsSimulationTest {
    private val up = Vec3(0f, 0.7071f, 0.7071f)          // 폰을 45° 세워 든 자세
    private val grav = up * 9.81f
    private val forward = Vec3(0f, 0.7071f, -0.7071f)    // Orientation.toRide 기준 '앞'
    private val right = Vec3.X

    private class Sim(val p: CuePipeline, seed: Int) {
        val rnd = Random(seed)
        var tNs = 1_000_000_000L
        var nowMs = 10_000L
        var frame = p.last
        fun noise(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
    }

    /** sec 동안 50 Hz 로 진행. lat/lon: 시간(초) → m/s². vib: 진동 진폭. gyro: 기본 회전 속도. */
    private fun Sim.drive(
        sec: Float, vib: Float = 0.05f, gyro: Float = 0.05f,
        lat: (Float) -> Float = { 0f }, lon: (Float) -> Float = { 0f }, vert: (Float) -> Float = { 0f },
        each: (Float, CueFrame) -> Unit = { _, _ -> },
    ) {
        var s = 0f
        while (s < sec) {
            val a = right * (lat(s) + noise(vib)) + forward * (lon(s) + noise(vib)) + up * (vert(s) + noise(vib))
            p.onGyro(abs(gyro + noise(gyro * 0.5f)), nowMs)
            frame = p.onAccel(a, grav, 0, tNs, nowMs)
            each(s, frame)
            tNs += 20_000_000L; nowMs += 20; s += 0.02f
        }
    }

    private fun Sim.screenOffOn(offSec: Long) {
        tNs += offSec * 1_000_000_000L; nowMs += offSec * 1000
        p.resetFilters()
    }

    /** 출발: 1.5 m/s² 4초. 점이 확실히 아래로 움직이고 보여야 한다. */
    private fun Sim.assertDeparture(label: String) {
        var maxY = 0f; var maxFade = 0f
        drive(4f, vib = 0.2f, gyro = 0.1f, lon = { 1.5f }) { s, f -> if (s > 1f) { maxY = max(maxY, f.offY); maxFade = max(maxFade, f.fade) } }
        assertTrue("$label: 출발에 점이 반응해야 함 (offY=$maxY)", maxY > 0.3f)
        assertTrue("$label: 출발 때 점이 또렷해야 함 (fade=$maxFade)", maxFade > 0.9f)
        assertTrue("$label: 출발 때는 '쉼'이 아니어야 함", !frame.resting)
    }

    /** 정차 60초: 점이 제자리로 돌아오고, 자동 숨김이면 사라지고, 아니면 '쉼' 표시. */
    private fun Sim.assertStopSettles(label: String) {
        drive(60f, vib = 0.03f, gyro = 0.02f)
        assertTrue("$label: 정차 후 점이 제자리(오프셋 ${frame.offX},${frame.offY})", abs(frame.offX) < 0.04f && abs(frame.offY) < 0.04f)
        assertTrue("$label: 정차 후 가속 크기 ${frame.accel} < 임계값", frame.accel < Defaults.MOVING_THRESHOLD)
        if (p.autoHideEnabled) assertEquals("$label: 자동 숨김", 0f, frame.fade, 0.01f)
        else assertTrue("$label: 항상 보임 모드에서 정차는 '쉼' 표시, 점은 그대로 또렷 (v0.4.0)", frame.resting && frame.fade > 0.95f)
    }

    @Test fun gentleRampThenStop() {
        for (vib in listOf(0f, 0.3f)) {
            val sim = Sim(CuePipeline(), 1)
            sim.drive(90f, vib = vib, lat = { s -> 0.8f * s / 90f })   // 0 → 0.8 m/s² 로 천천히 커지는 긴 커브
            sim.assertStopSettles("완만한 긴 커브(vib=$vib)")
            sim.assertDeparture("완만한 긴 커브 뒤 출발(vib=$vib)")
        }
    }

    @Test fun twoHourDriveKeepsResponding() {
        for (autoHide in listOf(true, false)) {
            val sim = Sim(CuePipeline().apply { autoHideEnabled = autoHide }, if (autoHide) 7 else 8)
            var cycle = 0
            while (sim.nowMs < 10_000L + 2 * 3600 * 1000L) {
                cycle++
                val tag = "autoHide=$autoHide 주기 $cycle"
                sim.assertDeparture(tag)
                // 시내: 진동 + 좌우 커브 + 제동
                sim.drive(30f, vib = 0.35f, gyro = 0.15f, lat = { s -> if (s in 10f..18f) 2f * sin(s) else 0f })
                sim.drive(3f, vib = 0.2f, lon = { -2.5f })
                // 고속도로: 큰 진동, 완만한 긴 커브(0.6 m/s² 까지), 과속방지턱
                sim.drive(120f, vib = 0.6f, gyro = 0.3f, lat = { s -> 0.6f * sin(s / 120f * Math.PI.toFloat()) })
                sim.drive(1f, vib = 0.3f, gyro = 0.9f, vert = { s -> if (s < 0.2f) 5f else 0f }, lon = { s -> if (s < 0.2f) -1.5f else 0f })
                // 손으로 폰을 잠깐 듦(자이로 2 rad/s) — 끝나면 다시 정상
                sim.drive(1.5f, vib = 2f, gyro = 2f)
                sim.drive(5f, vib = 0.3f, gyro = 0.1f, lon = { -2f })
                sim.assertStopSettles(tag)
                // 화면 꺼짐/켜짐, 센서 공백(4초), 타임스탬프 점프(뒤로·앞으로) 반복
                when (cycle % 4) {
                    0 -> sim.screenOffOn(45)
                    1 -> { sim.tNs += 4_000_000_000L; sim.nowMs += 4000 }
                    2 -> sim.tNs -= 3_000_000_000L
                    3 -> sim.tNs += 1_000_000_000_000L
                }
            }
            assertTrue("2시간 동안 여러 주기를 돌아야 함: $cycle", cycle > 20)
        }
    }

    @Test fun constantHandTremorDoesNotHideForeverOnHighway() {
        // 차량 진동으로 자이로가 평소 0.5 rad/s 안팎이어도(기준 1.0 미만) 입력 멈춤이 거의 없어야 한다.
        val sim = Sim(CuePipeline(), 3)
        var suppressed = 0; var n = 0
        sim.drive(300f, vib = 0.8f, gyro = 0.5f, lat = { s -> 1.5f * sin(s / 5f) }) { _, f -> n++; if (f.handHold) suppressed++ }
        assertTrue("억제 비율 ${suppressed.toFloat() / n}", suppressed.toFloat() / n < 0.05f)
    }

    @Test fun motionTestModeBypassesGuardAndHide() {
        val sim = Sim(CuePipeline(), 4)
        sim.drive(60f)                                    // 조용 → 자동 숨김
        assertEquals(0f, sim.frame.fade, 0.01f)
        sim.p.testUntilMs = sim.nowMs + 5000
        var maxX = 0f
        // 손으로 흔듦: 자이로 3 rad/s, 좌우 3 m/s² 2 Hz
        sim.drive(4f, vib = 0.2f, gyro = 3f, lat = { s -> 3f * sin(2f * Math.PI.toFloat() * 2f * s) }) { _, f -> maxX = max(maxX, abs(f.offX)) }
        assertTrue("움직임 확인 모드: 흔들면 점이 움직여야 함 ($maxX)", maxX > 0.3f)
        assertTrue(sim.frame.testing && sim.frame.fade > 0.9f)
    }

    @Test fun timestampJumpDoesNotFreezeFilter() {
        val p = MotionProcessor()
        val g = Vec3(0f, 0f, 9.81f)
        var t = 1_000_000_000L
        repeat(50) { p.process(Vec3.ZERO, g, 0, t); t += 20_000_000L }
        p.process(Vec3.ZERO, g, 0, t + 900_000_000_000L)       // 한 번 미래로 튐
        var o = DotOffset(0f, 0f)
        repeat(100) { o = p.process(Vec3(1.5f, 0f, 0f), g, 0, t); t += 20_000_000L }  // 다시 정상 시계
        assertTrue("타임스탬프가 튄 뒤에도 반응해야 함: ${o.x}", o.x < -0.3f)
    }
}

class SensorWatchdogTest {
    @Test fun reregistersThenReportsThenRecovers() {
        val w = SensorWatchdog()
        var now = 0L
        w.arm(now)
        repeat(100) { now += 20; w.onEvent(now) }
        assertEquals(SensorWatchdog.Action.NONE, w.check(now + 1000, true))
        assertEquals(SensorWatchdog.Action.NONE, w.check(now + 2400, true))
        assertEquals(SensorWatchdog.Action.REREGISTER, w.check(now + 2600, true))
        assertTrue(w.stalled)
        w.arm(now + 2600)
        assertEquals(SensorWatchdog.Action.NONE, w.check(now + 4000, true))
        assertEquals(SensorWatchdog.Action.REREGISTER_ALT, w.check(now + 5200, true))
        w.arm(now + 5200)
        assertEquals(SensorWatchdog.Action.NONE, w.check(now + 7000, true))
        assertEquals(SensorWatchdog.Action.REPORT_FAILED, w.check(now + 7800, true))
        assertTrue(w.failed)
        assertEquals(SensorWatchdog.Action.NONE, w.check(now + 12_000, true))
        assertEquals(SensorWatchdog.Action.REREGISTER, w.check(now + 17_900, true))
        assertEquals(SensorWatchdog.Action.REREGISTER_ALT, w.check(now + 28_000, true))
        assertEquals(SensorWatchdog.Action.RECOVERED, w.onEvent(now + 28_500))
        assertTrue(!w.stalled)
        assertEquals(1, w.stalls); assertEquals(1, w.failures); assertEquals(1, w.recoveries)
    }

    @Test fun quickRecoveryAfterReregister() {
        val w = SensorWatchdog()
        w.arm(0); w.onEvent(10)
        assertEquals(SensorWatchdog.Action.REREGISTER, w.check(3000, true))
        assertEquals(SensorWatchdog.Action.RECOVERED, w.onEvent(3100))
        assertEquals(0, w.failures)
    }

    @Test fun ignoresScreenOff() {
        val w = SensorWatchdog()
        w.arm(0); w.onEvent(10)
        assertEquals(SensorWatchdog.Action.NONE, w.check(60_000, false))
        w.arm(60_000)                   // 화면 켜짐 → 다시 잼
        assertEquals(SensorWatchdog.Action.NONE, w.check(61_000, true))
    }

    @Test fun rateMeterDropsToZero() {
        val r = RateMeter()
        var t = 0L
        repeat(150) { r.tick(t); t += 20 }
        assertEquals(50f, r.perSec, 2f)
        r.roll(t + 1500)
        assertEquals(0f, r.perSec, 0.01f)
    }
}
