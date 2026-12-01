package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

class HorizonTest {
    private val g = 9.81f
    private fun deg(d: Float) = d * PI.toFloat() / 180f

    /** 세로로 든 폰을 앞으로 pitchDeg 만큼 눕히고(화면이 하늘 쪽), 시계 방향으로 rollDeg 돌린 자세의 중력(기기 좌표). */
    private fun gravity(rollDeg: Float, pitchDeg: Float): Vec3 {
        val r = deg(rollDeg); val p = deg(pitchDeg)
        val inPlane = g * cos(p)
        return Vec3(-sin(r) * inPlane, cos(r) * inPlane, g * sin(p))
    }

    @Test fun uprightIsLevel() {
        val p = Horizon.pose(gravity(0f, 0f), 0)
        assertTrue(p.valid)
        assertEquals(0f, p.roll, 1e-4f); assertEquals(0f, p.pitch, 1e-4f)
    }

    @Test fun rollAndPitchRecovered() {
        for (r in listOf(-30f, -5f, 5f, 20f)) for (pt in listOf(-20f, 0f, 30f, 60f)) {
            val p = Horizon.pose(gravity(r, pt), 0)
            assertTrue(p.valid)
            assertEquals("roll $r", deg(r), p.roll, 1e-3f)
            assertEquals("pitch $pt", deg(pt), p.pitch, 1e-3f)
        }
    }

    // 화면이 시계 방향으로 돌면(오른쪽이 내려감) 지구 수평선은 화면에서 오른쪽이 더 높게(작은 y) 보여야 한다.
    @Test fun clockwiseRollRaisesRightEnd() {
        val p = Horizon.pose(gravity(10f, 20f), 0)
        val w = 1000f
        val yL = Horizon.yAt(0f, w / 2, 800f, p.roll); val yR = Horizon.yAt(w, w / 2, 800f, p.roll)
        assertTrue("오른쪽이 높아야 ($yL, $yR)", yR < yL)
        assertEquals(w * kotlin.math.tan(deg(10f)), yL - yR, 0.5f)
    }

    @Test fun flatOrSidewaysIsInvalid() {
        assertFalse(Horizon.pose(gravity(0f, 80f), 0).valid)       // 거의 평평하게 눕힘
        assertFalse(Horizon.pose(gravity(80f, 10f), 0).valid)      // 옆으로 눕힘(화면 회전 전)
        assertFalse(Horizon.pose(Vec3(0f, -g, 0f), 0).valid)       // 거꾸로
        assertFalse(Horizon.pose(Vec3.ZERO, 0).valid)
    }

    // 가로 화면(ROTATION_90: 기기를 반시계로 눕힘, 윗변이 왼쪽): 수평으로 든 경우 롤 0
    @Test fun landscapeLevel() {
        val p = Horizon.pose(Vec3(g, 0f, 0f), 1)
        assertTrue(p.valid); assertEquals(0f, p.roll, 1e-4f)
        val p3 = Horizon.pose(Vec3(-g, 0f, 0f), 3)
        assertTrue(p3.valid); assertEquals(0f, p3.roll, 1e-4f)
    }

    // 배의 흔들림 시뮬레이션: 롤 ±5°(주기 8초), 피치 ±3°(주기 6초), 사용자는 폰을 40° 눕혀 든다.
    // 롤은 거의 그대로 따라가고, 피치는 '평소 자세(40°)'를 빼고 흔들림만 남아야 한다.
    @Test fun boatMotionTracked() {
        val t = HorizonTracker()
        var ns = 1L; var maxRollErr = 0f; var maxPitchErr = 0f
        for (i in 0 until 50 * 120) {
            val s = i * 0.02f
            val roll = 5f * sin(2f * PI.toFloat() * s / 8f)
            val pitch = 3f * sin(2f * PI.toFloat() * s / 6f)
            t.update(gravity(roll, 40f + pitch), 0, ns); ns += 20_000_000L
            if (s > 60f) {
                maxRollErr = maxOf(maxRollErr, abs(t.roll - deg(roll)))
                maxPitchErr = maxOf(maxPitchErr, abs(t.pitchDev - deg(pitch)))
            }
        }
        println("수평선 추적 오차: 롤 ${maxRollErr * 180 / PI}° · 피치 ${maxPitchErr * 180 / PI}°")
        assertTrue("롤 오차 1° 이내", maxRollErr < deg(1f))
        // 피치는 평소 자세를 느리게 따라가는 평균(12초)이 흔들림 일부를 먹는다 — 3° 흔들림 중 1.5° 이내 오차면 충분 [추정].
        assertTrue("피치 오차 1.5° 이내", maxPitchErr < deg(1.5f))
    }

    // 자세를 천천히 바꾸면(40° → 20°) 피치 차이는 다시 0 근처로 돌아와 선이 화면 밖으로 나가지 않는다.
    @Test fun slowPostureChangeRecenters() {
        val t = HorizonTracker()
        var ns = 1L
        for (i in 0 until 50 * 10) { t.update(gravity(0f, 40f), 0, ns); ns += 20_000_000L }
        for (i in 0 until 50 * 60) { t.update(gravity(0f, 20f), 0, ns); ns += 20_000_000L }
        assertTrue("1분 뒤 가운데로 (${t.pitchDev})", abs(t.pitchDev) < deg(2f))
    }
}
