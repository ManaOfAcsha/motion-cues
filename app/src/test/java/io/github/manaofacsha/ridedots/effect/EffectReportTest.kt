package io.github.manaofacsha.ridedots.effect

import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.effect.EffectReport.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EffectReportTest {
    // 글 확인은 한국어 기준(기기 언어와 상관없이)
    init { T.override = "ko" }

    private var seq = 0
    private fun row(on: Boolean, misc: Int?, ride: String = "car_back", min: Int = 30, preset: String = "default",
                    random: Boolean = true, end: String = "user", horizon: Boolean = false, start: String = "") = mapOf(
        "start_local" to start,
        "session_id" to "s${seq++}", "condition" to if (on) "cues_on" else "cues_off",
        "assignment" to if (random) "random_block" else "manual",
        "duration_s" to (min * 60).toString(), "end_reason" to end, "preset" to preset,
        "ride_type" to ride, "misc_max" to (misc?.toString() ?: ""), "horizon" to if (horizon) "1" else "0",
    )

    @Test fun noData() {
        val r = EffectReport.build(emptyList())
        assertEquals(Verdict.NO_DATA, r.verdict)
        assertTrue(EffectReport.headline(r).contains("없어요"))
    }

    // 작은 표본에서는 차이가 커 보여도 결론을 내지 않는다.
    @Test fun tooEarlyEvenWithBigDifference() {
        val rows = listOf(row(true, 1), row(true, 2), row(true, 1), row(false, 6), row(false, 7), row(false, 6), row(false, 5))
        val r = EffectReport.build(rows)
        assertEquals(Verdict.TOO_EARLY, r.verdict)
        assertEquals(4, r.moreRides)
        val h = EffectReport.headline(r)
        assertTrue(h, h.contains("일러요") && h.contains("무작위 배정대로 4회쯤"))
    }

    @Test fun clearBenefit() {
        val on = listOf(2, 1, 3, 2, 1, 2, 3, 2)
        val off = listOf(5, 4, 6, 4, 5, 6, 4, 5)
        val r = EffectReport.build(on.map { row(true, it) } + off.map { row(false, it) })
        assertEquals(Verdict.LIKELY_HELPS, r.verdict)
        assertTrue(r.ciHigh < 0)
        val h = EffectReport.headline(r)
        assertTrue(h, h.contains("16회") && h.contains("2.9점 낮음") && h.contains("추정"))
    }

    // 모든 탑승 점수가 같아도 구간이 0 으로 줄지 않는다(표준편차 아래 한계) — 5:5, 1점 차이는 '효과'로 단정하지 않음.
    @Test fun identicalScoresDoNotOverclaim() {
        val r = EffectReport.build(List(5) { row(true, 3) } + List(5) { row(false, 4) })
        assertTrue("구간이 0 을 걸쳐야 (${r.ciLow}, ${r.ciHigh})", r.ciLow < 0 && r.ciHigh > 0)
        assertTrue(r.verdict == Verdict.UNCERTAIN || r.verdict == Verdict.NO_CLEAR_DIFF)
    }

    @Test fun littleSickness() {
        val r = EffectReport.build(List(5) { row(true, 0) } + List(5) { row(false, if (it == 0) 1 else 0) })
        assertEquals(Verdict.LITTLE_SICKNESS, r.verdict)
    }

    @Test fun worse() {
        val r = EffectReport.build(listOf(5, 6, 5, 6, 5, 6).map { row(true, it) } + listOf(2, 3, 2, 3, 2, 3).map { row(false, it) })
        assertEquals(Verdict.MAYBE_WORSE, r.verdict)
    }

    @Test fun noDifferenceWithManyRides() {
        val rnd = Random(3)
        val rows = List(30) { row(true, 3 + rnd.nextInt(-1, 2)) } + List(30) { row(false, 3 + rnd.nextInt(-1, 2)) }
        val r = EffectReport.build(rows)
        assertEquals(Verdict.NO_CLEAR_DIFF, r.verdict)
    }

    // 잡음이 큰 데이터: 평균 차이가 있어도 불확실하면 '더 타 보세요'와 필요한 횟수를 알려 준다.
    @Test fun uncertainAsksForMore() {
        val on = listOf(0, 6, 1, 7, 2)
        val off = listOf(3, 8, 2, 7, 6)
        val r = EffectReport.build(on.map { row(true, it) } + off.map { row(false, it) })
        assertEquals(Verdict.UNCERTAIN, r.verdict)
        assertTrue(r.moreRides > 0)
        assertTrue(EffectReport.headline(r).contains("우연"))
    }

    // 우연한 데이터로 '효과 있음'이 얼마나 자주 나오나(거짓 양성): 실제 차이 0, 켬·끔 각 5~10회, 2000번 모의.
    @Test fun falsePositiveRateUnderNullIsLow() {
        val rnd = Random(42)
        var claims = 0; val trials = 2000
        repeat(trials) {
            val n = 5 + rnd.nextInt(6)
            fun score() = (3 + rnd.nextInt(-2, 3)).coerceIn(0, 10)
            val r = EffectReport.build(List(n) { row(true, score()) } + List(n) { row(false, score()) })
            if (r.verdict == Verdict.LIKELY_HELPS) claims++
        }
        val rate = claims.toDouble() / trials
        println("차이 없는 데이터에서 '효과 있어 보임' 비율: $rate")
        assertTrue("거짓 '효과 있음' 3% 이하 ($rate)", rate <= 0.03)
    }

    // 검정력: 실제 2점 효과일 때 '도움'(효과 있어 보임·조금 도움) 판정 비율. 엄격한 기준(99%·점검)의 대가로 8회씩은 낮고,
    // 15회씩이면 대부분 잡아낸다. 숫자는 docs/EFFICACY.md §3 에 적었다.
    @Test fun detectsRealEffectWithModestRides() {
        fun power(n: Int): Double {
            val rnd = Random(7 + n)
            var found = 0; val trials = 1000
            repeat(trials) {
                fun s(m: Int) = (m + rnd.nextInt(-2, 3)).coerceIn(0, 10)
                val r = EffectReport.build(List(n) { row(true, s(2)) } + List(n) { row(false, s(4)) })
                if (r.verdict == Verdict.LIKELY_HELPS || r.verdict == Verdict.SMALL_HELP) found++
            }
            return found.toDouble() / trials
        }
        val p8 = power(8); val p15 = power(15)
        println("2점 효과 검출: 각 8회 ${(p8 * 100).toInt()}% · 각 15회 ${(p15 * 100).toInt()}%")
        assertTrue(p15 > 0.8)
        assertTrue(p8 > 0.25)
    }

    // 버스(멀미 큼)를 점 끔으로만 탔다면 단순 평균은 효과를 부풀린다 — 같은 탈것끼리 비교가 이를 드러낸다.
    @Test fun matchedComparisonRemovesConfounding() {
        val rows = List(5) { row(true, 2, "car_back") } + List(2) { row(true, 6, "bus") } +
            List(2) { row(false, 2, "car_back") } + List(5) { row(false, 6, "bus") }
        val r = EffectReport.build(rows)
        assertTrue("단순 차이는 크게 보임 (${r.diff})", r.diff < -1.5)
        assertEquals(0.0, r.matchedDiff!!, 1e-9)
        assertEquals(2, r.matchedGroups)
        assertTrue("층화 비교가 어긋나면 '효과'로 판정하지 않음 (${r.verdict})", r.verdict != Verdict.LIKELY_HELPS && r.verdict != Verdict.SMALL_HELP)
    }

    @Test fun excludesShortUnsurveyedAndInvalid() {
        val rows = listOf(row(true, 3), row(true, null), row(false, 4, end = "short"), row(false, 2),
            mapOf("condition" to "cues_failed", "misc_max" to "3"), row(true, 11))
        val r = EffectReport.build(rows)
        assertEquals(1, r.on.n); assertEquals(1, r.off.n)
        assertEquals(1, r.unsurveyed)
    }

    @Test fun presetRecommendationNeedsEnoughRidesAndGap() {
        val few = List(2) { row(true, 1, preset = "sensitive") } + List(3) { row(true, 4) } + List(5) { row(false, 5) }
        assertNull(EffectReport.build(few).recommendedPreset)
        val enough = List(3) { row(true, 1, preset = "sensitive") } + List(3) { row(true, 4) } + List(5) { row(false, 5) }
        assertEquals("sensitive", EffectReport.build(enough).recommendedPreset)
        val smallGap = List(3) { row(true, 3, preset = "sensitive") } + List(3) { row(true, 3) } + List(5) { row(false, 5) }
        assertNull(EffectReport.build(smallGap).recommendedPreset)
        val d = EffectReport.details(EffectReport.build(enough)) { it }
        assertTrue(d.joinToString().contains("과적합"))
    }

    // 직접 고른 탑승은 판정에서 뺀다(심할 것 같은 날만 켜는 치우침).
    @Test fun manualRidesExcludedFromVerdict() {
        val r = EffectReport.build(List(5) { row(true, 2, random = false) } + List(5) { row(false, 4) })
        assertEquals(5, r.manualRides)
        assertEquals(Verdict.TOO_EARLY, r.verdict)
        assertTrue(EffectReport.details(r) { it }.any { it.contains("직접 고른") && it.contains("뺐어요") })
    }

    // 켬 쪽에서만 설문을 많이 건너뛰면(심한 날 건너뛰기) '효과 있음'으로 판정하지 않는다.
    @Test fun unbalancedMissingSurveysBlockClaim() {
        val on = listOf(2, 1, 2, 1, 2, 1).map { row(true, it) } + List(4) { row(true, null) }
        val off = listOf(5, 4, 6, 4, 5, 6).map { row(false, it) }
        val r = EffectReport.build(on + off)
        assertEquals(4, r.unsurveyedOn)
        assertEquals(Verdict.UNCERTAIN, r.verdict)
        assertTrue(r.cautions.any { it.contains("설문") })
    }

    // 앞쪽 절반은 켬이 낮고 뒤쪽 절반은 반대면(적응·시기 영향) 판정하지 않는다.
    @Test fun timeTrendDisagreementBlocksClaim() {
        var day = 1
        fun r(on: Boolean, m: Int) = row(on, m, start = "2026-12-%02dT08:00:00+0900".format(day++))
        val rows = listOf(r(true, 0), r(false, 6), r(true, 0), r(false, 6), r(true, 1), r(false, 6), r(true, 0), r(false, 7)) +
            listOf(r(true, 3), r(false, 2), r(true, 3), r(false, 2), r(true, 3), r(false, 2), r(true, 3), r(false, 2))
        val rep = EffectReport.build(rows)
        assertTrue(rep.cautions.any { it.contains("앞쪽") })
        assertTrue(rep.verdict != Verdict.LIKELY_HELPS)
    }

    // 매 탑승마다 결과를 보는 사용자(반복해서 보기): 실제 차이 0 에서 10~60회 사이 한 번이라도 '효과 있어 보임'이 뜨는 비율.
    @Test fun repeatedLooksFalsePositiveBounded() {
        val rnd = Random(11)
        var anyClaim = 0; val trials = 500
        repeat(trials) {
            val rows = mutableListOf<Map<String, String>>()
            var claimed = false
            var block = emptyList<Boolean>()
            for (i in 0 until 60) {
                if (block.isEmpty()) block = io.github.manaofacsha.ridedots.motion.ConditionSchedule.newBlock(rnd)
                val on = block.first(); block = block.drop(1)
                val base = (2 + rnd.nextInt(-2, 4)).coerceIn(0, 10)
                rows += row(on, base, ride = listOf("car_back", "bus")[rnd.nextInt(2)], min = 10 + rnd.nextInt(60),
                    start = "2026-%02d-%02dT08:00:00+0900".format(1 + i / 28, 1 + i % 28))
                if (i >= 9 && EffectReport.build(rows).verdict == Verdict.LIKELY_HELPS) claimed = true
            }
            if (claimed) anyClaim++
        }
        val rate = anyClaim.toDouble() / trials
        println("매 탑승마다 확인(10~60회), 차이 없음: 한 번이라도 '효과 있어 보임' $rate")
        assertTrue("반복 확인 거짓 양성 6% 이하 ($rate)", rate <= 0.06)
    }

    @Test fun zeroDiffSaysSame() {
        val r = EffectReport.build(listOf(2, 3, 2, 3, 2, 3).map { row(true, it) } + listOf(3, 2, 3, 2, 3, 2).map { row(false, it) })
        assertTrue(EffectReport.headline(r), EffectReport.headline(r).contains("같음"))
    }

    @Test fun tQuantiles() {
        assertEquals(2.571, EffectReport.t975(5.0), 1e-3)
        assertEquals(2.571, EffectReport.t975(5.9), 1e-3)    // 보수적으로 내림
        assertEquals(1.96, EffectReport.t975(1e9), 1e-3)
        assertTrue(EffectReport.t975(31.0) >= 2.0395)          // 실제 2.0395 — 보수적
        assertTrue(EffectReport.t995(31.0) >= 2.744)
        assertEquals(3.169, EffectReport.t995(10.0), 1e-3)
    }

    /** v0.8.0 설문 없는 보조 지표: 무작위 배정 탑승의 불편 신호 비율·화면 연속 사용, 그리고 균일/깊이 점 */
    @Test fun implicit_lines_without_survey() {
        fun r(cond: String, signal: Boolean, use: Int, style: String = "uniform") = mapOf(
            "condition" to cond, "assignment" to "random_block", "duration_s" to "1800", "end_reason" to "user",
            "onset_s" to if (signal) "600" else "", "longest_use_s" to (use * 60).toString(), "dot_style" to style)
        val few = EffectReport.implicitLines(listOf(r("cues_on", false, 20), r("cues_off", true, 5)))
        assertTrue(few.first().contains("각각 3번"))
        val rows = List(4) { r("cues_on", it == 0, 20) } + List(4) { r("cues_off", it < 3, 8) } + List(3) { r("cues_on", false, 25, "depth") }
        val lines = EffectReport.implicitLines(rows)
        println(lines.joinToString("\n"))
        assertTrue(lines[0].contains("점 켬 14%") && lines[0].contains("끔 75%"))
        assertTrue(lines[1].contains("깊이 점 0%"))
        assertTrue(lines.last().contains("검증된 것 아님"))
        assertTrue(EffectReport.implicitLines(emptyList()).isEmpty())
    }
}
