package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

class MotionMathTest {
    private val eps = 1e-3f
    private val g = 9.81f

    @Test fun lowPassConvergesToStep() {
        val lp = LowPass(1.5f)
        lp.update(Vec3.ZERO, 0f)
        var v = Vec3.ZERO
        repeat(200) { v = lp.update(Vec3(1f, 0f, 0f), 0.02f) } // 4초
        assertEquals(1f, v.x, 1e-3f)
    }

    @Test fun lowPassAttenuatesHighFrequency() {
        val lp = LowPass(1.5f)
        var peak = 0f
        // 20Hz 진동(노면·손떨림)
        for (i in 0 until 500) {
            val t = i * 0.005f
            val v = lp.update(Vec3(sin(2 * Math.PI.toFloat() * 20f * t), 0f, 0f), 0.005f)
            if (i > 100) peak = maxOf(peak, kotlin.math.abs(v.x))
        }
        assertTrue("20Hz 진폭이 10% 이하로 줄어야 함: $peak", peak < 0.1f)
    }

    @Test fun lowPassHandlesIrregularDt() {
        val lp = LowPass(1f)
        lp.update(Vec3.ZERO, 0f)
        val a = lp.update(Vec3.X, 0.1f).x
        val lp2 = LowPass(1f)
        lp2.update(Vec3.ZERO, 0f)
        lp2.update(Vec3.X, 0.05f)
        val b = lp2.update(Vec3.X, 0.05f).x
        assertEquals(a, b, 0.05f) // 같은 시간이 흐르면 비슷한 응답
    }

    @Test fun flatPhoneForwardIsScreenUp() {
        // 평평하게 놓은 폰: 중력 위 = +z, 앞 = 화면 위(+y)
        val r = Orientation.toRide(Vec3(0f, 2f, 0f), Vec3(0f, 0f, g), 0)!!
        assertEquals(0f, r.lateral, eps)
        assertEquals(2f, r.longitudinal, eps)
    }

    @Test fun uprightPhoneForwardIsBackOfPhone() {
        // 세워 든 폰: 중력 위 = +y, 앞 = 폰 뒷면(-z)
        val r = Orientation.toRide(Vec3(0f, 0f, -2f), Vec3(0f, g, 0f), 0)!!
        assertEquals(2f, r.longitudinal, eps)
        assertEquals(0f, r.lateral, eps)
    }

    @Test fun tiltedPhoneForwardAcceleration() {
        // 45도 기울인 폰에 차량 앞 방향 가속 2 m/s²
        val th = Math.toRadians(45.0).toFloat()
        val up = Vec3(0f, sin(th), cos(th))
        val forward = Vec3(0f, cos(th), -sin(th)) // 수평, 사용자가 바라보는 쪽
        val r = Orientation.toRide(forward * 2f, up * g, 0)!!
        assertEquals(2f, r.longitudinal, eps)
        assertEquals(0f, r.lateral, eps)
    }

    @Test fun verticalBumpsAreIgnored() {
        val r = Orientation.toRide(Vec3(0f, 3f, 0f), Vec3(0f, g, 0f), 0)!!
        assertEquals(0f, r.magnitude, eps)
    }

    @Test fun lateralRightIsPositive() {
        val r = Orientation.toRide(Vec3(1.5f, 0f, 0f), Vec3(0f, 0f, g), 0)!!
        assertEquals(1.5f, r.lateral, eps)
    }

    @Test fun landscapeRotationRemapsAxes() {
        // ROTATION_90(반시계로 눕힘, 윗변이 왼쪽), 평평: 화면 오른쪽 = 기기 -y, 화면 위 = 기기 +x
        // (v0.1.0 은 이 매핑이 반대여서 가로 화면에서 점이 거꾸로 움직였다)
        val right = Orientation.toRide(Vec3(0f, -1f, 0f), Vec3(0f, 0f, g), 1)!!
        assertEquals(1f, right.lateral, eps)
        val fwd = Orientation.toRide(Vec3(1f, 0f, 0f), Vec3(0f, 0f, g), 1)!!
        assertEquals(1f, fwd.longitudinal, eps)
        assertEquals(0f, fwd.lateral, eps)
        // ROTATION_270(시계 방향으로 눕힘): 화면 오른쪽 = 기기 +y, 화면 위 = 기기 -x
        val r270 = Orientation.toRide(Vec3(-1f, 0f, 0f), Vec3(0f, 0f, g), 3)!!
        assertEquals(1f, r270.longitudinal, eps)
        val l270 = Orientation.toRide(Vec3(0f, 1f, 0f), Vec3(0f, 0f, g), 3)!!
        assertEquals(1f, l270.lateral, eps)
    }

    @Test fun uprightLandscapeForwardIsBackOfPhone() {
        // ROTATION_90 으로 세워 듦: 기기 +x 가 위(중력 반대), 앞 = 폰 뒷면(-z), 오른쪽 = 기기 -y
        val r = Orientation.toRide(Vec3(0f, 0f, -2f), Vec3(g, 0f, 0f), 1)!!
        assertEquals(2f, r.longitudinal, eps)
        assertEquals(0f, r.lateral, eps)
        val lat = Orientation.toRide(Vec3(0f, -1f, 0f), Vec3(g, 0f, 0f), 1)!!
        assertEquals(1f, lat.lateral, eps)
        // ROTATION_270 으로 세워 듦: 기기 -x 가 위
        val r270 = Orientation.toRide(Vec3(0f, 0f, -2f), Vec3(-g, 0f, 0f), 3)!!
        assertEquals(2f, r270.longitudinal, eps)
    }

    @Test fun forwardDoesNotFlipWhenRollingThroughSideways() {
        // 세로 고정 폰을 옆으로 세운 채 화면 안에서 굴림(-60°..60°): 앞(폰 뒷면) 부호가 바뀌면 안 된다.
        for (deg in -60..60 step 5) {
            val ph = Math.toRadians(deg.toDouble())
            val up = Vec3(cos(ph).toFloat(), sin(ph).toFloat(), 0f)
            val r = Orientation.toRide(Vec3(0f, 0f, -2f), up * g, 0)!!
            assertEquals("roll=$deg", 2f, r.longitudinal, 1e-2f)
        }
    }

    @Test fun degeneratePoseStillWorks() {
        // 세로 고정 폰을 옆으로 세움: 기기 x 축이 위(중력 반대)
        val r = Orientation.toRide(Vec3(0f, 0f, -2f), Vec3(g, 0f, 0f), 0)
        assertNotNull(r)
        assertEquals(2f, r!!.longitudinal, eps)
    }

    @Test fun noGravityReturnsNull() {
        assertNull(Orientation.toRide(Vec3.X, Vec3.ZERO, 0))
    }

    @Test fun dotsMoveOppositeToAcceleration() {
        val p = MotionProcessor(sensitivity = 1f, fullScaleAccel = 3f)
        // 앞으로 가속 → 점은 아래(+y)
        assertTrue(p.toOffset(RideAccel(0f, 1.5f)).y > 0f)
        // 오른쪽 가속(왼쪽 커브의 반대) → 점은 왼쪽(-x)
        assertTrue(p.toOffset(RideAccel(1.5f, 0f)).x < 0f)
        // 포화
        assertEquals(1f, p.toOffset(RideAccel(0f, 100f)).y, eps)
    }

    @Test fun processorFiltersAndTracksSustainedAcceleration() {
        val p = MotionProcessor()
        var off = DotOffset(0f, 0f)
        var t = 1_000_000_000L
        // 평평한 폰, 2초 동안 앞쪽 1.5 m/s² 가속 (50Hz)
        repeat(100) {
            off = p.process(Vec3(0f, 1.5f, 0f), Vec3(0f, 0f, g), 0, t)
            t += 20_000_000L
        }
        // 1.5/3 = 0.5. 큰 가속은 영점 학습에서 빠지므로(v0.2.0) 줄어들지 않는다.
        assertTrue("off.y=${off.y}", off.y in 0.47f..0.5f)
        assertEquals(0f, off.x, eps)
    }

    @Test fun startingDuringAccelerationIsNotTreatedAsBias() {
        val p = MotionProcessor()
        val first = p.process(Vec3(0f, 1.5f, 0f), Vec3(0f, 0f, 9.81f), 0, 1L)
        val second = p.process(Vec3(0f, 1.5f, 0f), Vec3(0f, 0f, 9.81f), 0, 20_000_001L)
        assertEquals(0f, first.y, eps) // 첫 샘플은 dt=0 이라 변화 없음
        assertTrue(second.y > 0f)
    }

    @Test fun biasRemovalSlowlyCancelsConstantOffset() {
        val p = MotionProcessor()
        var off = DotOffset(0f, 0f)
        var t = 1L
        // 센서 영점 오차 0.3 m/s² 가 5분 동안 지속
        repeat(15000) {
            off = p.process(Vec3(0.3f, 0f, 0f), Vec3(0f, 0f, g), 0, t)
            t += 20_000_000L
        }
        assertEquals(0f, off.x, 0.01f)
    }

    @Test fun sessionStats() {
        val s = SessionStats(movingThreshold = 0.4f)
        repeat(90) { s.add(0.1f) }
        repeat(10) { s.add(2.0f) }
        assertEquals(100L, s.samples)
        assertEquals(0.29f, s.mean, 1e-3f)
        assertEquals(2.0f, s.max, eps)
        assertEquals(0.1f, s.movingFraction, eps)
        assertEquals(2.1f, s.percentile(0.95f), 0.11f)
        assertEquals(0.2f, s.percentile(0.5f), 0.11f)
    }

    @Test fun autoHide() {
        val h = AutoHide(threshold = 0.35f, holdMs = 4000)
        assertFalse(h.update(0.1f, 0))
        assertTrue(h.update(0.5f, 1000))
        assertTrue(h.update(0.1f, 4000))
        assertFalse(h.update(0.1f, 5001))
    }

    @Test fun longCurveDoesNotLeaveReverseCue() {
        // v0.1.0 결함: 2 m/s² 커브 20초 뒤 직선으로 돌아오면 점이 반대쪽으로 약 48% 쏠렸다.
        val p = MotionProcessor()
        var t = 1L
        var off = DotOffset(0f, 0f)
        repeat(1000) { off = p.process(Vec3(2f, 0f, 0f), Vec3(0f, 0f, g), 0, t); t += 20_000_000L }
        assertEquals("커브 중에는 계속 보여야 함", -2f / 3f, off.x, 0.02f)
        repeat(100) { off = p.process(Vec3.ZERO, Vec3(0f, 0f, g), 0, t); t += 20_000_000L }
        assertEquals("직선 복귀 후 반대 쏠림 없음", 0f, off.x, 0.05f)
    }

    @Test fun biasEstimateIsCapped() {
        val p = MotionProcessor(biasGate = 10f, biasMax = 0.5f)
        var t = 1L
        var off = DotOffset(0f, 0f)
        repeat(30000) { off = p.process(Vec3(1.5f, 0f, 0f), Vec3(0f, 0f, g), 0, t); t += 20_000_000L }
        // 영점은 0.5 까지만 빼므로 1.0 m/s² 가 남는다 → -1/3
        assertEquals(-1f / 3f, off.x, 0.02f)
    }

    @Test fun handMotionGuardNeedsSustainedRotationToConfirm() {
        val gd = HandMotionGuard(gyroThreshold = 1.0f, sustainMs = 120, gapMs = 100, settleMs = 300, holdMs = 500)
        gd.onGyro(0.4f, 10)                       // 차량 회전 수준: 무시
        assertTrue(!gd.holdingAt(20) && !gd.handMovingAt(20))
        gd.onGyro(2.5f, 100)                      // 순간 한 번: 입력만 잠깐 멈춤, 손 움직임 확정은 아님
        assertTrue(gd.holdingAt(100) && !gd.handMovingAt(100))
        gd.onGyro(0.3f, 120)
        assertTrue(gd.holdingAt(390) && !gd.holdingAt(420))   // settle 300 ms 뒤 풀림
        // 연속 회전 140 ms(20 ms 간격) → 확정
        var t = 1000L
        while (t <= 1140L) { gd.onGyro(1.5f, t); t += 20 }
        assertTrue(gd.handMovingAt(1140))
        assertTrue(gd.holdingAt(1600) && !gd.holdingAt(1700)) // hold 500 ms
        // 기준 아래로 한 번 떨어지면 연속이 끊긴다
        val g2 = HandMotionGuard(gyroThreshold = 1.0f, sustainMs = 120)
        g2.onGyro(1.5f, 0); g2.onGyro(1.5f, 60); g2.onGyro(0.5f, 80); g2.onGyro(1.5f, 100); g2.onGyro(1.5f, 160)
        assertTrue(!g2.handMovingAt(160))
        // 샘플 사이가 gap 보다 벌어져도 끊긴다
        val g3 = HandMotionGuard(gyroThreshold = 1.0f, sustainMs = 120, gapMs = 100)
        g3.onGyro(1.5f, 0); g3.onGyro(1.5f, 150)
        assertTrue(!g3.handMovingAt(150))
    }

    @Test fun processorHoldKeepsStateAndRelaxes() {
        val p = MotionProcessor()
        val g = Vec3(0f, 0f, 9.81f)
        var t = 1_000_000_000L
        var o = DotOffset(0f, 0f)
        repeat(100) { o = p.process(Vec3(1.5f, 0f, 0f), g, 0, t); t += 20_000_000L }
        val held = p.hold(t); t += 20_000_000L
        assertEquals(o.x, held.x, 1e-6f)                 // 제자리
        var r = held
        repeat(75) { r = p.hold(t, relaxTauSec = 1.5f); t += 20_000_000L }   // 1.5초
        assertEquals(o.x * kotlin.math.exp(-1f), r.x, 0.02f)
    }

    @Test fun faderIsIndependentOfSampleRate() {
        val a = Fader(0.25f); val b = Fader(0.25f)
        repeat(25) { a.update(1f, 0.02f) }   // 50 Hz, 0.5초
        repeat(100) { b.update(1f, 0.005f) } // 200 Hz, 0.5초
        assertEquals(a.value, b.value, 0.02f)
        assertTrue(a.value > 0.8f)
    }

    @Test fun autoHidePokeShowsRightAfterStart() {
        val h = AutoHide(threshold = 0.3f, holdMs = 30_000)
        h.poke(0)
        assertTrue(h.update(0f, 10_000))
        assertFalse(h.update(0f, 31_000))
    }

    @Test fun visibleFractionCounted() {
        val s = SessionStats()
        repeat(3) { s.add(1f, true) }
        s.add(1f, false)
        assertEquals(0.75f, s.visibleFraction, eps)
    }

    @Test fun conditionBlocksAreBalanced() {
        repeat(50) { seed ->
            val b = ConditionSchedule.newBlock(kotlin.random.Random(seed))
            assertTrue(b.size == 4 || b.size == 6)
            assertEquals(b.size / 2, b.count { it })
            assertEquals(b, ConditionSchedule.decode(ConditionSchedule.encode(b)))
        }
        assertTrue(ConditionSchedule.decode(null).isEmpty())
    }
}
