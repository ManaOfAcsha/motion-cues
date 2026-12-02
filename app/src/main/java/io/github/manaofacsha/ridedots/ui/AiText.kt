package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.ai.Forecast
import io.github.manaofacsha.ridedots.ai.Remedy
import io.github.manaofacsha.ridedots.ai.Signal
import io.github.manaofacsha.ridedots.context.Ctx
import java.util.Locale

/** 기기 안 AI 상태를 화면 글로 바꾼다(안드로이드 의존 없음 — 캡처 테스트·JVM 테스트 공용). */
object AiText {
    private fun pct(v: Double) = String.format(Locale.US, "%.0f%%", v * 100)
    /** 화면에는 10% 단위로만(정밀해 보이는 숫자가 측정된 정확도처럼 읽히지 않게) */
    fun roundPct(v: Double) = "${(Math.round(v * 10).toInt() * 10).coerceIn(0, 100)}%"

    /**
     * v0.10.0 홈 예보 카드: 글 대신 신호등(level) + 큰 글자(big) + 짧은 배지. 자세한 설명·고지는 [ForecastCard.body](ⓘ 창)로.
     * 한계·추정 표시는 지우지 않고 배지("추정"/"배우는 중")로 남긴다(docs/UX.md §11 원칙 6).
     */
    fun forecastCard(running: Boolean, now: Forecast.Now?, remedy: Remedy?, ai: Ai.Snapshot, ctx: Ctx, onsetMarked: Boolean): ForecastCard {
        val note = T.r("참고용 추정이에요. 정확도는 아직 확인하지 않았고, 의료적 판단이 아니에요. 운전 중에는 쓰지 마세요.",
            "This is an estimate for reference only. Its accuracy hasn't been checked yet, and it isn't medical advice. Don't use it while driving.")
        if (!running) {
            val t = ai.trained
            val (line, badge) = when {
                t.ridesUsed == 0 -> T.r("켜고 타면 멀미를 미리 알려요", "Turn on when you ride for early warnings") to null
                !t.learned -> T.r("불편하면 '불편할 때 누르기'를 눌러요", "Tap 'I feel sick' when queasy") to T.r("배우는 중", "Learning")
                else -> T.r("✓ 나에게 맞춰 배웠어요", "✓ Tuned to you") to null
            }
            val more = when {
                t.ridesUsed == 0 -> T.r("켜고 타면 1분마다 '앞으로 10분 안에 불편해질 가능성'을 알려 드려요. 처음에는 문헌을 참고한 대략적인 기준(검증 전)으로 시작하고, 탈수록 나에게 맞춰져요.",
                    "Turn it on when you ride, and every minute it shows your chance of feeling sick in the next 10 minutes. It starts from a rough baseline based on published studies (not yet validated) and adapts to you the more you ride.")
                !t.learned -> T.r("탑승 ${t.ridesUsed}번 기록, '불편할 때 누르기' ${t.strongOnsets}/${Forecast.MIN_RIDES}번. ${Forecast.MIN_RIDES}번 모이면 '내 예보'가 돼요.",
                    "${t.ridesUsed} rides recorded, 'I feel sick' ${t.strongOnsets}/${Forecast.MIN_RIDES}. At ${Forecast.MIN_RIDES}, it becomes your own forecast.")
                else -> T.r("탑승 ${t.ridesUsed}번으로 배운 나만의 예보예요.", "Your own forecast, learned from ${t.ridesUsed} rides.")
            }
            return ForecastCard(T.r("멀미 예보", "Sickness forecast"), "$more\n\n$note", -1, false,
                big = "", bigSub = line, badge = badge,
                learnDone = if (t.ridesUsed > 0 && !t.learned) t.strongOnsets.coerceAtMost(Forecast.MIN_RIDES) else 0,
                learnTotal = if (t.ridesUsed > 0 && !t.learned) Forecast.MIN_RIDES else 0)
        }
        val vehicle = if (ctx.vehicle) ctx.label else null
        val ctxLine = vehicle?.let { T.r("탈것: $it", "Vehicle: $it") }.orEmpty()
        val tailor = remedy?.let { T.r("이번 탑승: ${it.short} (맞는 완화법 찾기)", "This ride: ${it.short} (What helps me)") }.orEmpty()
        if (now == null) {
            return ForecastCard(T.r("멀미 예보", "Sickness forecast"),
                listOf(T.r("1분쯤 흔들림을 재고 나서 알려 드려요.", "It measures motion for about a minute first."), ctxLine, tailor, note).filter { it.isNotBlank() }.joinToString("\n"),
                -1, true, onsetMarked, big = T.r("재는 중", "Measuring"), bigSub = T.r("1분쯤 걸려요", "Takes about 1 min"), badge = T.r("추정", "Estimate"), vehicle = vehicle)
        }
        val level = when (now.level) { Forecast.Level.CLEAR -> 0; Forecast.Level.CAUTION -> 1; Forecast.Level.SOON -> 2 }
        val (big, sub) = when {
            now.level == Forecast.Level.SOON -> T.r("바깥 보세요", "Look outside") to T.r("2~3분 동안 화면 끄기", "Screen off for 2 to 3 min")
            now.minutesToSoon != null -> T.r("${now.minutesToSoon}분 뒤", "In ${now.minutesToSoon} min") to T.r("불편해질 수 있어요", "You may feel sick")
            else -> T.r("괜찮아요", "All good") to T.r("멀미 걱정이 적어요", "Low sickness risk")
        }
        val eta = when {
            now.level == Forecast.Level.SOON -> T.r("지금 2~3분만 화면에서 눈을 떼고 앞(바깥)을 보세요.", "Look away from the screen and out the front for 2 to 3 minutes now.")
            now.minutesToSoon != null -> T.r("이대로면 약 ${now.minutesToSoon}분 뒤 '곧 불편'이에요.", "At this rate, 'Sick soon' in about ${now.minutesToSoon} min.")
            else -> T.r("지금 같으면 당분간 낮은 편이에요.", "Low for now at this rate.")
        }
        val why = now.reason?.takeIf { now.level != Forecast.Level.CLEAR }
        val learning = if (now.learning) T.r("아직 배우는 중이라 대략적인 기준(검증 전)이 섞여 있어요.", "Still learning, so this partly uses a rough baseline (not yet validated).")
            else T.r("10분 안에 불편해질 가능성은 약 ${roundPct(now.p)}예요.", "About ${roundPct(now.p)} chance of feeling sick within 10 min.")
        return ForecastCard(
            T.r("멀미 예보", "Sickness forecast"),
            listOf(T.r("지금: ${now.level.label}", "Now: ${now.level.label}"), eta, why?.let { T.r("이유: $it", "Why: $it") }.orEmpty(), learning, ctxLine, tailor, note)
                .filter { it.isNotBlank() }.joinToString("\n"),
            level, true, onsetMarked,
            big = big, bigSub = sub, badge = if (now.learning) T.r("배우는 중", "Learning") else T.r("추정", "Estimate"), reason = why, vehicle = vehicle,
        )
    }

    fun modelHeadline(ai: Ai.Snapshot): String {
        val t = ai.trained
        return when {
            t.ridesUsed == 0 -> T.r("아직 기록이 없어요. 켜고 타면 이 폰 안에서 '앞으로 10분 안에 불편해질 가능성'을 배워요. 처음에는 문헌을 참고한 대략적인 기준(검증 전)으로 시작해요.",
                "No records yet. Turn it on when you ride, and this phone learns your chance of feeling sick in the next 10 minutes. It starts from a rough baseline based on published studies (not yet validated).")
            !t.learned -> T.r("배우는 중이에요(탑승 ${t.ridesUsed}번, '불편할 때 누르기' ${t.strongOnsets}번). ${Forecast.MIN_RIDES}번 모이면 '내 예보'라고 알려 드릴게요.",
                "Learning (${t.ridesUsed} rides, 'I feel sick' ${t.strongOnsets} times). After ${Forecast.MIN_RIDES}, it will say 'your forecast'.")
            else -> T.r("탑승 ${t.ridesUsed}번으로 배웠어요. 흔들림이 쌓이는 속도와 화면을 본 시간 등을 보고 나에게 맞춰 예보해요.",
                "Learned from ${t.ridesUsed} rides. It tailors the forecast to you using how fast motion builds up, screen time and more.")
        }
    }

    fun modelDetails(ai: Ai.Snapshot): List<String> {
        val t = ai.trained
        if (t.ridesUsed == 0) return emptyList()
        val c = t.calibration
        val out = mutableListOf<String>()
        val quick = ai.rides.count { it.quick != null }
        out += T.r("확실한 단서('불편할 때 누르기') ${t.strongOnsets}번, 한 번 누르기 ${quick}번", "Strong signals ('I feel sick'): ${t.strongOnsets}, quick taps: $quick")
        if (c.n >= 5) {
            out += T.r("예보 점검(확실한 기록이 있는 탑승 ${c.n}번을 앞선 탑승만 보고 맞혀 본 값): 평균 예보 ${pct(c.meanP)}, 실제 ${pct(c.meanY)}",
                "Forecast check (${c.n} rides with strong records, each predicted from earlier rides only): average forecast ${pct(c.meanP)}, actual ${pct(c.meanY)}") +
                if (c.skill > 0.05) T.r(". 늘 같은 값을 말하는 것보다 ${pct(c.skill)} 나아요", ". ${pct(c.skill)} better than always guessing the same value")
                else T.r(". 아직 '늘 같은 값'보다 낫다고 하기는 어려워요", ". Not yet clearly better than always guessing the same value")
        }
        val rel = ai.reliability
        out += T.r("약한 단서를 믿는 정도(내 기록으로 고쳐 가요): ", "Trust in weak signals (adjusted from your records): ") + Signal.entries.joinToString(", ") { s -> "${shortName(s)} ${pct(rel[s]?.mean ?: 0.0)}" }
        out += T.r("약한 단서는 멀미를 감지한다고 검증되지 않은 짐작이에요. 확실한 단서는 '불편할 때 누르기'예요.", "Weak signals are guesses, not proven to detect sickness. The reliable signal is 'I feel sick'.")
        out += T.r("참고용 알림이에요. 의료기기가 아니고, 멀미를 진단하거나 예방하지 않아요.", "For reference only. RideDots is not a medical device and does not diagnose or prevent motion sickness.")
        return out
    }

    private fun shortName(s: Signal) = when (s) {
        Signal.BREATH -> T.r("호흡하기 열기", "Opened Breathe")
        Signal.SCREEN_AWAY -> T.r("화면을 끄고 안 봄", "Screen off, not looking")
        Signal.STOP_EARLY -> T.r("타는 중에 끔", "Turned off mid-ride")
    }
}
