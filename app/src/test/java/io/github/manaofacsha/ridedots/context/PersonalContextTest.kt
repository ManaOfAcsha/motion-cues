package io.github.manaofacsha.ridedots.context

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * 탈것 인식 개선(v0.8.0)의 홀드아웃 정확도 — **합성 데이터**(실제 탑승 기록이 아님. 공개 데이터셋은 docs/AI.md 참고).
 * 시나리오: 회장 승용차(커브에서 폰이 돌아 자기장 세기가 출렁임 + 일부 차는 직진에서도 전기 장치로 출렁임) · 시내버스 · 전철.
 */
class PersonalContextTest {
    private data class W(val truth: Ctx, val old: WindowFeatures, val new: WindowFeatures)

    private fun f(rnd: Random, v: ClosedFloatingPointRange<Double>, h: ClosedFloatingPointRange<Double>, mag: Double, rot: Double) =
        WindowFeatures(rnd.nextDouble(v.start, v.endInclusive), 0.6, rnd.nextDouble(h.start, h.endInclusive), mag, 0.6, 0.0, 500, rot)

    private fun windows(rnd: Random, n: Int, evCar: Boolean): List<W> = (0 until n).flatMap {
        val list = mutableListOf<W>()
        // 승용차: 30%는 커브(회전 중 자기장 출렁임 3~8 µT, 회전 빼면 0.3~1.5). evCar 면 직진에서도 3~5 µT.
        val turning = rnd.nextDouble() < 0.3
        val base = if (evCar) rnd.nextDouble(3.0, 5.0) else rnd.nextDouble(0.3, 1.5)
        val turnMag = rnd.nextDouble(3.0, 8.0)
        val carNew = f(rnd, 0.08..0.35, 0.1..0.6, base, if (turning) 0.7 else 0.1)
        list += W(Ctx.ROAD, carNew.copy(magStd = if (turning) maxOf(base, turnMag) else base, magRotFraction = 0.0), carNew)
        val bus = f(rnd, 0.2..0.6, 0.2..0.8, rnd.nextDouble(0.3, 2.0), if (rnd.nextDouble() < 0.3) 0.6 else 0.1)
        list += W(Ctx.ROAD, bus.copy(magStd = if (bus.magRotFraction > 0.5) rnd.nextDouble(3.0, 6.0) else bus.magStd, magRotFraction = 0.0), bus)
        val rail = f(rnd, 0.05..0.2, 0.05..0.3, rnd.nextDouble(4.0, 15.0), 0.1)
        list += W(Ctx.RAIL, rail.copy(magRotFraction = 0.0), rail)
        list
    }

    private fun acc(ws: List<W>, pick: (W) -> Ctx) = ws.count { pick(it) == it.truth }.toDouble() / ws.size

    @Test fun holdout_rules_rotation_gate_and_personal_correction() {
        for (ev in listOf(false, true)) {
            val rnd = Random(if (ev) 9 else 4)
            val all = windows(rnd, 200, ev).shuffled(rnd)
            val train = all.take(all.size / 2); val test = all.drop(all.size / 2)
            val old = acc(test) { ContextRules.classify(it.old) }
            val gated = acc(test) { ContextRules.classify(it.new) }
            // 사용자가 탑승 몇 번에서 '지금 차예요/기차예요'로 고친 창 = 훈련 쪽의 30개만
            val personal = PersonalContext(train.take(30).map { it.new to it.truth })
            val withPersonal = acc(test) { w -> ContextRules.classify(w.new).let { c -> if (c.vehicle) personal.classify(w.new) ?: c else c } }
            println("[탈것 합성 홀드아웃${if (ev) " · 직진에서도 자기장이 출렁이는 차" else ""}] 규칙(이전) %.1f%% → 회전 중 자기장 빼기 %.1f%% → + 개인 보정(정정 30창) %.1f%% (시험 %d창)"
                .format(old * 100, gated * 100, withPersonal * 100, test.size))
            assertTrue(gated >= old)
            assertTrue(withPersonal >= gated)
            if (!ev) assertTrue("gated=$gated", gated > 0.9) else assertTrue("personal=$withPersonal", withPersonal > gated + 0.15)
        }
    }

    @Test fun personal_needs_examples_and_stays_local() {
        val f = WindowFeatures(0.2, 0.6, 0.3, 4.0, 0.6, 0.0, 500)
        assertEquals(null, PersonalContext(emptyList()).classify(f))
        val p = PersonalContext(List(3) { f to Ctx.ROAD })
        assertEquals(Ctx.ROAD, p.classify(f))
        // 아주 다른 창(배처럼 큰 기울기·다른 진동)은 기억과 멀어 규칙에 맡긴다
        assertEquals(null, p.classify(WindowFeatures(0.02, 0.1, 0.01, 0.1, 6.0, 0.0, 500)))
        // 파일 왕복
        val file = java.io.File.createTempFile("ctx", ".csv")
        val st = PersonalContextStore(file); st.clear()
        st.add(listOf(f, f.copy(samples = 10)), Ctx.RAIL) // 샘플 적은 창은 버림
        assertEquals(1, st.load().examples.size)
        assertEquals(Ctx.RAIL, st.load().examples.single().second)
    }

    @Test fun correction_locks_vehicle_for_the_ride() {
        val d = ContextDetector()
        val wins = d.correct(Ctx.ROAD)
        assertTrue(wins.isEmpty())
        assertEquals(Ctx.ROAD, d.stable)
        assertEquals(Ctx.ROAD, d.userLock)
        d.reset(); assertEquals(null, d.userLock)
    }
}
