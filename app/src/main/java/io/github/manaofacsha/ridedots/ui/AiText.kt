package io.github.manaofacsha.ridedots.ui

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

    fun forecastCard(running: Boolean, now: Forecast.Now?, remedy: Remedy?, ai: Ai.Snapshot, ctx: Ctx, onsetMarked: Boolean): ForecastCard {
        if (!running) {
            val t = ai.trained
            val body = when {
                t.ridesUsed == 0 -> "켜고 타면 1분마다 '앞으로 10분 안에 불편해질 가능성'을 알려 드려요. 처음엔 문헌을 참고해 정한 대략적인 기준(검증 전)으로 시작해 탈수록 나에게 맞춰져요."
                !t.learned -> "탑승 ${t.ridesUsed}번 기록 · 아직 배우는 중이에요('속 불편해요' ${t.strongOnsets}/${Forecast.MIN_RIDES}). 불편할 때 한 번만 눌러 주세요."
                else -> "탑승 ${t.ridesUsed}번으로 배운 나만의 예보예요. 켜고 타면 1분마다 알려 드려요."
            }
            return ForecastCard("멀미 예보 (참고용)", "$body\n운전 중에는 쓰지 마세요.", -1, false)
        }
        val ctxLine = if (ctx.vehicle) "탈것: ${ctx.label}" else ""
        val tailor = remedy?.let { "이번 탑승: ${it.short}(맞춤 찾기)" }.orEmpty()
        if (now == null) {
            return ForecastCard("멀미 예보 · 재는 중",
                listOf("1분쯤 흔들림을 재고 나서 알려 드려요.", ctxLine, tailor).filter { it.isNotBlank() }.joinToString("\n"),
                -1, true, onsetMarked)
        }
        val level = when (now.level) { Forecast.Level.CLEAR -> 0; Forecast.Level.CAUTION -> 1; Forecast.Level.SOON -> 2 }
        val eta = when {
            now.level == Forecast.Level.SOON -> "지금 2~3분만 화면에서 눈을 떼고 앞(바깥)을 보세요."
            now.minutesToSoon != null -> "이대로면 약 ${now.minutesToSoon}분 뒤 '곧 불편'이에요."
            else -> "지금 흐름이면 당분간 낮은 편이에요."
        }
        val why = now.reason?.takeIf { now.level != Forecast.Level.CLEAR }?.let { "이유: $it" }.orEmpty()
        val learning = if (now.learning) "아직 배우는 중이라 대략적인 기준(검증 전)이 섞여 있어요." else ""
        val note = "참고용 · 정확도 확인 전 · 의료적 판단 아님"
        return ForecastCard(
            "멀미 예보: ${now.level.label}" + if (now.learning) " (배우는 중·참고용)" else " (10분 안 약 ${roundPct(now.p)}·참고용)",
            listOf(eta, why, learning, listOf(ctxLine, tailor).filter { it.isNotBlank() }.joinToString(" · "), note).filter { it.isNotBlank() }.joinToString("\n"),
            level, true, onsetMarked,
        )
    }

    fun modelHeadline(ai: Ai.Snapshot): String {
        val t = ai.trained
        return when {
            t.ridesUsed == 0 -> "아직 기록이 없어요. 켜고 타면 이 폰 안에서 '앞으로 10분 안에 불편해질 가능성'을 배워요. 처음엔 문헌을 참고해 정한 대략적인 기준(검증 전)으로 시작해요."
            !t.learned -> "배우는 중(탑승 ${t.ridesUsed}번, '속 불편해요' ${t.strongOnsets}번). '속 불편해요'가 ${Forecast.MIN_RIDES}번 모이면 '내 예보'라고 말할게요."
            else -> "탑승 ${t.ridesUsed}번으로 배웠어요. 흔들림이 쌓이는 속도·화면 보는 시간 등으로 나에게 맞춰 예보해요."
        }
    }

    fun modelDetails(ai: Ai.Snapshot): List<String> {
        val t = ai.trained
        if (t.ridesUsed == 0) return emptyList()
        val c = t.calibration
        val out = mutableListOf<String>()
        out += "확실한 단서('속 불편해요') ${t.strongOnsets}번 · 한 번 누르기 ${ai.rides.count { it.quick != null }}번"
        if (c.n >= 5) {
            out += "예보 점검(확실한 기록이 있는 ${c.n}탑승, 앞선 탑승만 보고 맞혀 본 값): 평균 예보 ${pct(c.meanP)} · 실제 ${pct(c.meanY)}" +
                if (c.skill > 0.05) " · 늘 같은 값으로 찍는 것보다 ${pct(c.skill)} 나음" else " · 아직 '늘 같은 값'보다 낫다고 하기 어려워요"
        }
        val rel = ai.reliability
        out += "약한 단서 믿음 정도(내 기록으로 고쳐 감): " + Signal.entries.joinToString(" · ") { s -> "${shortName(s)} ${pct(rel[s]?.mean ?: 0.0)}" }
        out += "약한 단서는 멀미를 '감지'한다고 검증된 게 아니라 짐작이에요. 확실한 건 '속 불편해요'예요."
        out += "참고용 알림이에요. 의료기기가 아니며 멀미를 진단·예방하지 않아요."
        return out
    }

    private fun shortName(s: Signal) = when (s) {
        Signal.BREATH -> "호흡 도우미"
        Signal.SCREEN_AWAY -> "화면 끄고 안 봄"
        Signal.STOP_EARLY -> "타는 중 끔"
    }
}
