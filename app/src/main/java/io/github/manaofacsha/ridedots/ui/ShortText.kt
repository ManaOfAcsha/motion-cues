package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.ai.Bandit
import io.github.manaofacsha.ridedots.ai.Forecast
import io.github.manaofacsha.ridedots.dose.OnsetModel
import io.github.manaofacsha.ridedots.effect.EffectReport
import java.util.Locale

/**
 * v0.10.0 '글 줄이기'(docs/UX.md §11): 내 기록 카드마다 결론 한 줄(≤ 약 20자) + 막대 값.
 * 긴 근거·한계 문장은 기존 headline/details 를 "자세히 ▸" 안에 그대로 둔다(지우지 않음).
 * 안드로이드 의존 없음 — JVM 테스트(ShortTextTest) 대상.
 */
object ShortText {
    /** 막대 하나. tone: 0 노랑 · 1 라임 · 2 분홍 · 3 하늘 */
    data class BarData(val label: String, val fraction: Double, val value: String, val tone: Int = 0, val strong: Boolean = false, val desc: String? = null)
    data class Card(val line: String, val bars: List<BarData> = emptyList(), val few: Boolean = false)

    fun model(ai: Ai.Snapshot): Card {
        val t = ai.trained
        val n = Forecast.MIN_RIDES
        val learn = BarData("배운 정도", t.strongOnsets.coerceAtMost(n).toDouble() / n, "${t.strongOnsets.coerceAtMost(n)}/${n}번", 3,
            desc = "'불편해요' 기록 ${t.strongOnsets}번, ${n}번이면 내 예보")
        return when {
            t.ridesUsed == 0 -> Card("아직 기록 없음 · 켜고 타 보세요")
            !t.learned -> Card("배우는 중", listOf(learn))
            else -> Card("✓ 내 예보 준비됨", listOf(learn.copy(tone = 1, value = "다 배움")))
        }
    }

    /** 맞는 완화법: 순위 1~3(막대 = 가장 맞을 가능성). 탑승이 적으면 값 옆에 '?' */
    fun tailor(s: Bandit.State, paused: String?): Card {
        if (paused != null) return Card(paused.substringBefore('.').take(24))
        if (s.total < 1.0) return Card("켜면 탑승마다 바꿔 봐요")
        val ranked = s.arms.sortedByDescending { s.pBest[it.remedy] ?: 0.0 }.take(3)
        val medals = listOf("1", "2", "3")
        val bars = ranked.mapIndexed { i, a ->
            val p = s.pBest[a.remedy] ?: 0.0
            val few = a.rides < Bandit.FEW_RIDES
            // 값 칸에 횟수를 쓰면 점수로 읽혔다(5초 테스트 2차) → 말로: 높음/보통/낮음. 횟수는 낭독·자세히에.
            BarData("${medals[i]}. ${a.remedy.short}", p, when { p >= 0.5 -> "높음"; p >= 0.2 -> "보통"; else -> "낮음" }, if (i == 0) 1 else 0, strong = i == 0,
                desc = "${i + 1}위 ${a.remedy.short}, 맞을 가능성 약 ${pct10(p)}, ${a.rides}번 탐" + if (few) ", 아직 불확실" else "")
        }
        val best = ranked.first()
        val pb = s.pBest[best.remedy] ?: 0.0
        val line = when {
            s.learning -> "배우는 중 · 지금은 '${best.remedy.short}' 앞섬"
            pb >= Bandit.CLEAR_BEST -> "내게 맞는 건 '${best.remedy.short}'"
            else -> "아직 비슷해요 · '${best.remedy.short}' 조금 앞섬"
        }
        return Card(line, bars, few = ranked.any { it.rides < Bandit.FEW_RIDES })
    }

    fun pattern(p: OnsetModel.Profile?): Card {
        if (p == null || p.ridesUsed == 0) return Card("불편할 때 '불편해요'를 눌러 주세요")
        val n = OnsetModel.MIN_ONSETS
        if (!p.ready) return Card("배우는 중",
            listOf(BarData("배운 정도", p.onsets.coerceAtMost(n).toDouble() / n, "${p.onsets.coerceAtMost(n)}/${n}번", 3,
                desc = "'불편해요' 기록 ${p.onsets}/${n}번")))
        val m = p.typicalMinutes?.toInt()?.coerceAtLeast(1)
        return Card(if (m != null) "보통 ${m}분쯤 불편해져요" else "✓ 미리 알림 준비됨")
    }

    /** 점 효과: 켬/끔 평균 멀미 점수(0~10) 막대 2개 + 판정 한 줄(추정) */
    fun effect(r: EffectReport.Report?): Card {
        if (r == null || r.verdict == EffectReport.Verdict.NO_DATA) return Card("아직 비교할 기록이 없어요")
        val line = when (r.verdict) {
            EffectReport.Verdict.NO_DATA -> "아직 비교할 기록이 없어요"
            EffectReport.Verdict.TOO_EARLY -> "아직 일러요 · " + if (r.moreRides > 40) "수십 번 더" else "${r.moreRides}번쯤 더"
            EffectReport.Verdict.LITTLE_SICKNESS -> "둘 다 멀미가 거의 없어요"
            EffectReport.Verdict.LIKELY_HELPS -> "효과 있어 보여요 (추정)"
            EffectReport.Verdict.SMALL_HELP -> "조금 도움 (추정)"
            EffectReport.Verdict.NO_CLEAR_DIFF -> "차이가 거의 없어요 (추정)"
            EffectReport.Verdict.MAYBE_WORSE -> "켰을 때 더 불편 (추정)"
            EffectReport.Verdict.UNCERTAIN -> "아직 우연일 수 있어요"
        }
        // '점(화면의 점)'과 '점(점수)'이 한 줄에 섞이면 헷갈린다(5초 테스트) → 라벨 '켰을 때/껐을 때', 값은 숫자만
        fun bar(label: String, a: EffectReport.Arm, tone: Int) = BarData(label, if (a.n == 0) 0.0 else a.mean / 10.0,
            if (a.n == 0) "-" else f1(a.mean), tone, desc = "점 $label: " + if (a.n == 0) "기록 없음" else "멀미 점수 평균 ${f1(a.mean)}, ${a.n}번")
        return Card(line, listOf(bar("켰을 때", r.on, 1), bar("껐을 때", r.off, 2)))
    }

    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v)
    private fun pct10(v: Double) = "${(Math.round(v * 10).toInt() * 10).coerceIn(0, 100)}%"
}
