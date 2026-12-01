package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.context.Ctx
import kotlin.math.sqrt

/**
 * 탑승 중 1초마다 값을 받아 1분 특징([Forecast.Minute])과 수동 신호([SignalEvent])를 만든다.
 * 서비스(CueService)가 부르고, 안드로이드 의존이 없어 JVM 테스트로 확인한다.
 *
 * 수동 신호 규칙(근거·한계는 docs/AI.md — 어느 것도 멀미 감지로 검증되지 않은 '약한 단서'):
 *  - SCREEN_AWAY: 화면을 [SCREEN_USE_MIN]분 넘게 켜 두었다가 끄고, [AWAY_MIN]분 넘게 다시 안 켰다.
 *    단 끄기 직전이 탈것이었을 때만(걷기·멈춤이면 내린 것일 수 있다). 신호 시각 = 끈 때.
 *  - STOP_EARLY: 사용자가 정지를 눌렀을 때 탈것으로 인식 중이고 [STOP_MIN]분 넘게 탔다. 신호 시각 = 정지한 때.
 *  - BREATH: '속 불편해요'가 아닌 길로 호흡 도우미를 열었다.
 */
class RideTracker(val startHour: Int) {
    private var lastMinute = -1
    private val energyAt = ArrayList<Pair<Int, Double>>() // (분, 에너지=노출량²)
    private val screenSec = ArrayList<Int>()   // 분마다 화면 켜진 초
    private var curScreen = 0
    private var curRail = 0
    val minutes = ArrayList<Forecast.Minute>()
    val signals = ArrayList<SignalEvent>()

    private var screenOnSinceSec = 0.0
    private var screenOffAtSec: Double? = null
    private var offFromVehicle = false
    private var wasOn = true
    private var awayMarked = false
    /** 화면을 끊지 않고 가장 오래 본 시간(초) — '설문 없는 효과 지표'(길수록 탈 만했다고 짐작) [추정] */
    var longestUseSec = 0.0
        private set

    /** 1초마다. [sec] = 탑승 시작부터 초, [dose] = 지금 누적 노출량, [ctx] = 안정된 탈것 인식 */
    fun tick(sec: Double, dose: Double, lowFreqShare: Double, screenOn: Boolean, ctx: Ctx) {
        if (screenOn) curScreen++
        if (ctx == Ctx.RAIL || ctx == Ctx.BOAT) curRail++
        // 화면 신호
        if (screenOn && !wasOn) {
            val off = screenOffAtSec
            if (off != null && !awayMarked && offFromVehicle && sec - off >= AWAY_MIN * 60) mark(Signal.SCREEN_AWAY, off)
            screenOnSinceSec = sec; screenOffAtSec = null
        } else if (!screenOn && wasOn) {
            screenOffAtSec = sec
            offFromVehicle = sec - screenOnSinceSec >= SCREEN_USE_MIN * 60 && (ctx.vehicle || ctx == Ctx.UNKNOWN)
        } else if (!screenOn) {
            val off = screenOffAtSec
            if (off != null && !awayMarked && offFromVehicle && sec - off >= AWAY_MIN * 60) mark(Signal.SCREEN_AWAY, off)
        }
        if (screenOn) longestUseSec = maxOf(longestUseSec, sec - screenOnSinceSec)
        wasOn = screenOn
        val minute = (sec / 60).toInt()
        if (minute > lastMinute && sec >= 60) {
            lastMinute = minute
            val e = dose * dose
            energyAt += minute to e
            screenSec += curScreen; curScreen = 0
            val railNow = curRail >= 30; curRail = 0
            // 5'분' 전 값(틱이 밀려 분이 건너뛰어도 개수가 아니라 분으로 찾는다 — 레드팀 ML L1)
            val e5 = energyAt.lastOrNull { it.first <= minute - 5 }?.second ?: 0.0
            val scr5 = screenSec.takeLast(5).let { l -> l.sum() / (60.0 * l.size) }
            minutes += Forecast.Minute(minute, dose, sqrt((e - e5).coerceAtLeast(0.0)), lowFreqShare, scr5.coerceIn(0.0, 1.0), railNow)
        }
    }

    private fun mark(s: Signal, sec: Double) {
        if (s == Signal.SCREEN_AWAY) awayMarked = true
        if (signals.none { it.type == s }) signals += SignalEvent(s, (sec / 60).toInt())
    }

    fun onBreathOpened(sec: Double) = mark(Signal.BREATH, sec)

    fun onUserStop(sec: Double, ctx: Ctx) { if (ctx.vehicle && sec >= STOP_MIN * 60) mark(Signal.STOP_EARLY, sec) }

    /** 지금 분 특징(예보용). 1분이 안 됐으면 null */
    val current: Forecast.Minute? get() = minutes.lastOrNull()

    companion object {
        const val SCREEN_USE_MIN = 3
        const val AWAY_MIN = 5
        const val STOP_MIN = 5
    }
}
