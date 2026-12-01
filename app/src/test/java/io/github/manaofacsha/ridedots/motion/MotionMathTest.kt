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
        // ROTATION_90(왼쪽으로 눕힘), 평평: 화면 오른쪽 = 기기 +y, 화면 위 = 기기 -x
        val right = Orientation.toRide(Vec3(0f, 1f, 0f), Vec3(0f, 0f, g), 1)!!
        assertEquals(1f, right.lateral, eps)
        val fwd = Orientation.toRide(Vec3(-1f, 0f, 0f), Vec3(0f, 0f, g), 1)!!
        assertEquals(1f, fwd.longitudinal, eps)
        // ROTATION_270
        val r270 = Orientation.toRide(Vec3(1f, 0f, 0f), Vec3(0f, 0f, g), 3)!!
        assertEquals(1f, r270.longitudinal, eps)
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
        // 1.5/3 = 0.5 에서 느린 바이어스 제거(약 16초 시정수)로 2초 뒤 10% 남짓 줄어든다
        assertTrue("off.y=${off.y}", off.y in 0.4f..0.5f)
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
}
