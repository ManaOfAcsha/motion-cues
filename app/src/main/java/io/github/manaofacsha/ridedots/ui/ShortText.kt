package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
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
        val learn = BarData(T.r("배운 정도", "Learned"), t.strongOnsets.coerceAtMost(n).toDouble() / n, T.r("${t.strongOnsets.coerceAtMost(n)}/${n}번", "${t.strongOnsets.coerceAtMost(n)}/$n"), 3,
            desc = T.r("'불편할 때 누르기' ${t.strongOnsets}번 기록, ${n}번 모이면 내 예보가 돼요", "'I feel sick' tapped ${t.strongOnsets} times. Your own forecast starts at $n"))
        return when {
            t.ridesUsed == 0 -> Card(T.r("아직 기록이 없어요. 켜고 타 보세요", "No records yet. Turn on and ride"))
            !t.learned -> Card(T.r("배우는 중", "Learning"), listOf(learn))
            else -> Card(T.r("✓ 내 예보가 준비됐어요", "✓ Your forecast is ready"), listOf(learn.copy(tone = 1, value = T.r("다 배움", "Done"))))
        }
    }

    /** 맞는 완화법: 순위 1~3(막대 = 가장 맞을 가능성). 탑승이 적으면 값 옆에 '?' */
    fun tailor(s: Bandit.State, paused: String?): Card {
        if (paused != null) return Card(paused.substringBefore('.').take(24))
        if (s.total < 1.0) return Card(T.r("켜면 탑승마다 바꿔 봐요", "Tries a new one each ride"))
        val ranked = s.arms.sortedByDescending { s.pBest[it.remedy] ?: 0.0 }.take(3)
        val medals = listOf("1", "2", "3")
        val bars = ranked.mapIndexed { i, a ->
            val p = s.pBest[a.remedy] ?: 0.0
            val few = a.rides < Bandit.FEW_RIDES
            // 값 칸에 횟수를 쓰면 점수로 읽혔다(5초 테스트 2차) → 말로: 높음/보통/낮음. 횟수는 낭독·자세히에.
            BarData("${medals[i]}. ${a.remedy.short}", p, when { p >= 0.5 -> T.r("높음", "High"); p >= 0.2 -> T.r("보통", "Medium"); else -> T.r("낮음", "Low") }, if (i == 0) 1 else 0, strong = i == 0,
                desc = T.r("${i + 1}위 ${a.remedy.short}, 맞을 가능성 약 ${pct10(p)}, ${a.rides}번 탐", "No. ${i + 1} ${a.remedy.short}, about ${pct10(p)} likely to suit you, ${a.rides} rides") +
                    if (few) T.r(", 아직 불확실", ", still uncertain") else "")
        }
        val best = ranked.first()
        val pb = s.pBest[best.remedy] ?: 0.0
        val line = when {
            s.learning -> T.r("배우는 중, 지금은 '${best.remedy.short}' 앞섬", "Learning. '${best.remedy.short}' leads for now")
            pb >= Bandit.CLEAR_BEST -> T.r("내게 맞는 건 '${best.remedy.short}'", "Best for you: '${best.remedy.short}'")
            else -> T.r("아직 비슷해요. '${best.remedy.short}' 조금 앞섬", "Still close. '${best.remedy.short}' slightly ahead")
        }
        return Card(line, bars, few = ranked.any { it.rides < Bandit.FEW_RIDES })
    }

    fun pattern(p: OnsetModel.Profile?): Card {
        if (p == null || p.ridesUsed == 0) return Card(T.r("불편하면 '불편할 때 누르기'를 눌러요", "Tap 'I feel sick' when queasy"))
        val n = OnsetModel.MIN_ONSETS
        if (!p.ready) return Card(T.r("배우는 중", "Learning"),
            listOf(BarData(T.r("배운 정도", "Learned"), p.onsets.coerceAtMost(n).toDouble() / n, T.r("${p.onsets.coerceAtMost(n)}/${n}번", "${p.onsets.coerceAtMost(n)}/$n"), 3,
                desc = T.r("'불편할 때 누르기' 기록 ${p.onsets}/${n}번", "'I feel sick' tapped ${p.onsets}/$n"))))
        val m = p.typicalMinutes?.toInt()?.coerceAtLeast(1)
        return Card(if (m != null) T.r("보통 ${m}분쯤 불편해져요", "Usually sick after about $m min") else T.r("✓ 미리 알림이 준비됐어요", "✓ Early warning ready"))
    }

    /** 점 효과: 켬/끔 평균 멀미 점수(0~10) 막대 2개 + 판정 한 줄(추정) */
    fun effect(r: EffectReport.Report?): Card {
        if (r == null || r.verdict == EffectReport.Verdict.NO_DATA) return Card(T.r("아직 비교할 기록이 없어요", "Nothing to compare yet"))
        val line = when (r.verdict) {
            EffectReport.Verdict.NO_DATA -> T.r("아직 비교할 기록이 없어요", "Nothing to compare yet")
            EffectReport.Verdict.TOO_EARLY -> if (r.moreRides > 40) T.r("아직 일러요. 수십 번 더 타 보세요", "Too early. Ride dozens more times") else T.r("아직 일러요. ${r.moreRides}번쯤 더 타 보세요", "Too early. About ${r.moreRides} more rides")
            EffectReport.Verdict.LITTLE_SICKNESS -> T.r("둘 다 멀미가 거의 없어요", "Little sickness either way")
            EffectReport.Verdict.LIKELY_HELPS -> T.r("효과 있어 보여요 (추정)", "Seems to help (estimate)")
            EffectReport.Verdict.SMALL_HELP -> T.r("조금 도움이 돼요 (추정)", "Helps a little (estimate)")
            EffectReport.Verdict.NO_CLEAR_DIFF -> T.r("차이가 거의 없어요 (추정)", "Little difference (estimate)")
            EffectReport.Verdict.MAYBE_WORSE -> T.r("켰을 때 더 불편해요 (추정)", "Worse with dots on (estimate)")
            EffectReport.Verdict.UNCERTAIN -> T.r("아직 우연일 수 있어요", "Could still be chance")
        }
        // '점(화면의 점)'과 '점(점수)'이 한 줄에 섞이면 헷갈린다(5초 테스트) → 라벨 '켰을 때/껐을 때', 값은 숫자만
        fun bar(label: String, a: EffectReport.Arm, tone: Int) = BarData(label, if (a.n == 0) 0.0 else a.mean / 10.0,
            if (a.n == 0) "-" else f1(a.mean), tone, desc = if (a.n == 0) T.r("점 $label: 기록 없음", "$label: no records")
            else T.r("점 $label: 멀미 점수 평균 ${f1(a.mean)}, ${a.n}번", "$label: average sickness score ${f1(a.mean)}, ${a.n} rides"))
        return Card(line, listOf(bar(T.r("켰을 때", "Dots on"), r.on, 1), bar(T.r("껐을 때", "Dots off"), r.off, 2)))
    }

    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v)
    private fun pct10(v: Double) = "${(Math.round(v * 10).toInt() * 10).coerceIn(0, 100)}%"
}
