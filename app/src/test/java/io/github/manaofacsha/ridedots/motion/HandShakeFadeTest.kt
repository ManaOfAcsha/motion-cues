package io.github.manaofacsha.ridedots.motion

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * 회장 제보(2026-12-01 18:30): "좌우로 좀만 움직여도 점이 완전히 사라지고, 가만히 있으면 뜬다."
 * 폰을 손에 들고 좌우로 흔드는 동작(평행이동 ±5 cm + 작은 회전, 0.5~3 Hz)을 합성해, 흔드는 중·후에
 * 점 진하기가 기준(0.95) 아래로 떨어지지 않음을 고정한다. 항상 보임(기본)·움직일 때만 보이기 둘 다,
 * 화면 회전(세로↔가로)이 도중에 바뀌는 경우까지.
 */
class HandShakeFadeTest {
    private val up = Vec3(0f, 0.7071f, 0.7071f)
    private val grav = up * 9.81f
    private val right = Vec3.X
    private val forward = Vec3(0f, 0.7071f, -0.7071f)

    private class Sim(val p: CuePipeline, seed: Int) {
        val rnd = Random(seed)
        var tNs = 1_000_000_000L
        var nowMs = 10_000L
        var frame = p.last
        fun n(a: Float) = (rnd.nextFloat() * 2f - 1f) * a
    }

    private fun Sim.still(sec: Float) {
        var s = 0f
        while (s < sec) {
            p.onGyro(abs(n(0.03f)), nowMs)
            frame = p.onAccel(right * n(0.04f) + forward * n(0.04f), grav, 0, tNs, nowMs)
            tNs += 20_000_000L; nowMs += 20; s += 0.02f
        }
    }

    /**
     * 손 흔들기: 평행이동 x = A·sin(2πft) → 가속 -A(2πf)²·sin, 회전 ω = W·sin(2πft+0.7) → 접선 가속 r·dω/dt.
     * rotateAt: 이 시각(초)에 화면이 가로로 돈다(흔들다 자동 회전이 걸리는 경우).
     */
    private fun Sim.shake(f: Float, a: Float, w: Float, sec: Float, rotateAt: Float = -1f, each: (Float, CueFrame) -> Unit) {
        val om = 2f * PI.toFloat() * f
        var s = 0f
        while (s < sec) {
            val lat = -a * om * om * sin(om * s) + 0.2f * w * om * cos(om * s + 0.7f)
            val rot = if (rotateAt in 0f..s) 1 else 0
            p.onGyro(abs(w * sin(om * s + 0.7f)) + abs(n(0.03f)), nowMs)
            frame = p.onAccel(right * (lat + n(0.1f)) + forward * n(0.1f) + up * n(0.1f), grav, rot, tNs, nowMs)
            each(s, frame)
            tNs += 20_000_000L; nowMs += 20; s += 0.02f
        }
    }

    private val cases = listOf(
        // (주파수 Hz, 평행이동 진폭 m, 회전 진폭 rad/s)
        Triple(0.5f, 0.05f, 0.2f), Triple(1f, 0.05f, 0.5f), Triple(2f, 0.04f, 0.8f), Triple(3f, 0.03f, 0.8f),
        Triple(1.5f, 0.05f, 1.5f), Triple(3f, 0.04f, 2.5f),
    )

    @Test fun alwaysVisibleModeNeverDims() {
        for ((i, c) in cases.withIndex()) for (rotate in listOf(-1f, 1.2f)) {
            val (f, a, w) = c
            val sim = Sim(CuePipeline().apply { autoHideEnabled = false }, 100 + i)
            sim.still(10f)                                   // 정차 '쉼' 상태에서 시작
            var lo = 1f
            sim.shake(f, a, w, 3f, rotate) { _, fr -> lo = min(lo, fr.fade) }
            sim.still(5f).also { lo = min(lo, sim.frame.fade) }
            assertTrue("항상 보임: f=$f A=$a W=$w 회전=$rotate 최저 진하기 $lo", lo > 0.95f)
        }
    }

    @Test fun autoHideModeVisibleStaysVisible() {
        for ((i, c) in cases.withIndex()) {
            val (f, a, w) = c
            val sim = Sim(CuePipeline().apply { autoHideEnabled = true }, 200 + i)
            sim.p.autoHide.poke(sim.nowMs)
            sim.still(5f)                                    // 켠 직후 30초 보임 구간
            var lo = 1f
            sim.shake(f, a, w, 3f) { _, fr -> lo = min(lo, fr.fade) }
            var s = 0f
            while (s < 5f) { sim.still(0.1f); lo = min(lo, sim.frame.fade); s += 0.1f }
            assertTrue("움직일 때만 보이기(보이는 중): f=$f W=$w 최저 진하기 $lo", lo > 0.95f)
        }
    }

    @Test fun autoHideModeHiddenAppearsWhenShaken() {
        for ((i, c) in cases.withIndex()) {
            val (f, a, w) = c
            val sim = Sim(CuePipeline().apply { autoHideEnabled = true }, 300 + i)
            sim.still(40f)
            assertTrue(sim.frame.fade < 0.05f)
            var lateLo = 1f
            sim.shake(f, a, w, 3f) { s, fr -> if (s > 1.5f) lateLo = min(lateLo, fr.fade) }
            var s = 0f
            while (s < 5f) { sim.still(0.1f); lateLo = min(lateLo, sim.frame.fade); s += 0.1f }
            assertTrue("숨김 중 흔들면 떠야 하고, 멈춘 뒤에도 사라지지 않아야 함: f=$f W=$w 최저 $lateLo", lateLo > 0.95f)
        }
    }
}
