package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.ai.Bandit
import io.github.manaofacsha.ridedots.ai.Remedy
import io.github.manaofacsha.ridedots.dose.OnsetModel
import io.github.manaofacsha.ridedots.effect.EffectReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v0.10.0 글 줄이기: 결론 한 줄은 짧게(≤ 24자), 숫자는 막대로, 추정 표시는 남긴다. */
class ShortTextTest {
    // 글 확인은 한국어 기준(기기 언어와 상관없이)
    init { T.override = "ko" }

    private fun short(s: String) = assertTrue("너무 김(${s.length}): $s", s.length <= 24)

    @Test fun empty_states_are_one_short_line() {
        val m = ShortText.model(Ai.compute(emptyList()))
        short(m.line); assertTrue(m.bars.isEmpty())
        short(ShortText.pattern(null).line)
        short(ShortText.effect(null).line)
        short(ShortText.tailor(Ai.compute(emptyList()).bandit, null).line)
    }

    @Test fun tailor_ranks_top3_by_chance_and_marks_few_rides() {
        val s = Bandit.State(
            listOf(Bandit.Arm(Remedy.UNIFORM, 2.0, 3.0, 4), Bandit.Arm(Remedy.DEPTH, 3.0, 1.0, 9),
                Bandit.Arm(Remedy.HORIZON, 2.0, 2.0, 3), Bandit.Arm(Remedy.EARLY, 1.0, 3.0, 2)),
            mapOf(Remedy.UNIFORM to 0.1, Remedy.DEPTH to 0.6, Remedy.HORIZON to 0.25, Remedy.EARLY to 0.05))
        val c = ShortText.tailor(s, null)
        short(c.line)
        assertEquals(3, c.bars.size)
        assertTrue(c.bars[0].label.contains("깊이 점")); assertTrue(c.bars[0].strong)
        assertEquals("높음", c.bars[0].value)          // 값은 말로(횟수는 점수로 읽힘)
        assertEquals("보통", c.bars[1].value)
        assertTrue(c.few)                              // 적게 탄 방법이 있으면 캡션에 '아직 탄 횟수 적음
        assertTrue(c.bars.zipWithNext().all { (a, b) -> a.fraction >= b.fraction })
    }

    @Test fun pattern_learning_shows_progress_bar() {
        val rides = listOf(OnsetModel.Ride("a", 1, 1800.0, 20.0, 14.0, 900.0, null, null))
        val c = ShortText.pattern(OnsetModel.profile(rides))
        assertEquals(1, c.bars.size); assertTrue(c.bars[0].value.endsWith("/${OnsetModel.MIN_ONSETS}번"))
    }

    @Test fun effect_two_bars_and_estimate_badge() {
        fun row(i: Int, on: Boolean, misc: Int) = mapOf("session_id" to "s$i", "condition" to if (on) "cues_on" else "cues_off",
            "assignment" to "random_block", "duration_s" to "1800", "end_reason" to "user", "preset" to "default",
            "ride_type" to "car_back", "misc_max" to "$misc", "start_local" to "2026-12-%02dT08:00:00+0900".format(1 + i % 28))
        val on = listOf(2, 1, 3, 2, 1, 2, 2, 1); val off = listOf(5, 4, 6, 4, 5, 3, 5, 4)
        val rows = on.indices.flatMap { listOf(row(it * 2, true, on[it]), row(it * 2 + 1, false, off[it])) }
        val c = ShortText.effect(EffectReport.build(rows))
        short(c.line)
        assertEquals(2, c.bars.size)
        assertTrue(c.bars[0].fraction < c.bars[1].fraction)
        if (c.line.contains("효과")) assertTrue(c.line.contains("추정"))
    }
}
