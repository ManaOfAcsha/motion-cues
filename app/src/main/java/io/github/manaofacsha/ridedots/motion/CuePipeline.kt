package io.github.manaofacsha.ridedots.motion

/**
 * 센서 한 샘플 → 화면에 그릴 점 상태. CueService.onSensorChanged 의 계산을 안드로이드 없이 옮겨 와
 * 몇 시간짜리 주행도 JVM 시뮬레이션으로 검증할 수 있게 했다(v0.2.2).
 */
data class CueFrame(
    /** 점 오프셋(-1..1, 손 움직임 억제 반영) */
    val offX: Float,
    val offY: Float,
    /** 0..1 최종 진하기(자동 숨김·쉼·손 억제 반영) */
    val fade: Float,
    /** 필터 후 수평 가속 크기(m/s²) */
    val accel: Float,
    /** 손 움직임 억제 계수(1 = 억제 없음) */
    val guardGain: Float,
    /** 자동 숨김 판단상 보여야 하는지 */
    val active: Boolean,
    /** 보이는 중이지만 조용해서 '쉼'(옅게) 상태인지 — 정차·등속에서 점이 거의 안 움직이는 게 정상임을 알려 준다 */
    val resting: Boolean,
    /** '움직임 확인' 모드 중인지 */
    val testing: Boolean,
) {
    val handSuppressed: Boolean get() = guardGain < 0.5f
    /** 연구 통계의 '점이 보였다' 기준 */
    val visible: Boolean get() = fade > 0.3f
}

class CuePipeline(
    val processor: MotionProcessor = MotionProcessor(),
    val guard: HandMotionGuard = HandMotionGuard(),
    val autoHide: AutoHide = AutoHide(),
    val fader: Fader = Fader(),
) {
    var autoHideEnabled = true
    var hasGyro = true
    /** 이 시각(ms)까지 '움직임 확인' 모드: 손 억제·자동 숨김·쉼을 끄고 점을 또렷하게 보여 준다. */
    var testUntilMs = Long.MIN_VALUE
    private var lastFrameMs = Long.MIN_VALUE
    private var quietSinceMs = Long.MIN_VALUE

    var last: CueFrame = CueFrame(0f, 0f, 0f, 0f, 1f, false, false, false)
        private set

    fun onGyro(rateRadS: Float, nowMs: Long) = guard.onGyro(rateRadS, nowMs)

    /** 센서를 다시 붙였을 때(화면 켜짐·감시견 재등록): 필터만 초기화, 보임 상태는 유지. */
    fun resetFilters() = processor.reset()

    fun onAccel(linear: Vec3, gravity: Vec3, rotation: Int, timestampNs: Long, nowMs: Long): CueFrame {
        val off = processor.process(linear, gravity, rotation, timestampNs)
        val mag = processor.lastRide.magnitude
        val testing = nowMs <= testUntilMs
        val g = when {
            testing -> 1f
            hasGyro -> guard.update(nowMs)
            else -> 1f
        }
        val handMoving = g < 0.5f
        val active = testing || !autoHideEnabled || autoHide.update(if (handMoving) 0f else mag, nowMs)
        // 쉼: 보이는 중인데 REST_AFTER_MS 넘게 조용하면 점을 옅게(정상적으로 멈춘 상태라는 표시).
        if (mag >= autoHide.threshold || handMoving) quietSinceMs = Long.MIN_VALUE
        else if (quietSinceMs == Long.MIN_VALUE) quietSinceMs = nowMs
        val resting = !testing && active && quietSinceMs != Long.MIN_VALUE && nowMs - quietSinceMs >= REST_AFTER_MS
        val target = when {
            !active -> 0f
            resting -> REST_LEVEL
            else -> 1f
        }
        val dt = if (lastFrameMs == Long.MIN_VALUE) 0f else ((nowMs - lastFrameMs).coerceIn(0L, 500L)) / 1000f
        lastFrameMs = nowMs
        val fade = fader.update(target, dt) * g
        last = CueFrame(off.x * g, off.y * g, fade, mag, g, active, resting, testing)
        return last
    }

    companion object {
        const val REST_AFTER_MS = 3_000L
        /** 쉼 상태 진하기(평소 대비). 너무 옅으면 '꺼졌다'로 오해할 수 있어 절반 정도 [추정]. */
        const val REST_LEVEL = 0.5f
    }
}

/**
 * 센서 감시견(v0.2.2): 화면이 켜져 있는데 STALL_MS 넘게 점 계산용 센서 샘플이 오지 않으면
 * ① 센서를 다시 등록(REREGISTER) → ② 그래도 안 오면 실패 알림(REPORT_FAILED), 이후 RETRY_MS 마다 재시도.
 * 샘플이 다시 오면 RECOVERED. 멈춘 동안 서비스는 점을 숨긴다(멈춘 점을 '정상'처럼 보여 주지 않게).
 */
class SensorWatchdog(val stallMs: Long = STALL_MS, val retryMs: Long = RETRY_MS) {
    enum class Action { NONE, REREGISTER, REPORT_FAILED, RECOVERED }
    private enum class State { OK, RETRIED, FAILED }

    private var state = State.OK
    private var lastEventMs = Long.MIN_VALUE
    private var lastActionMs = 0L

    var stalls = 0; private set
    var recoveries = 0; private set
    var failures = 0; private set
    val stalled: Boolean get() = state != State.OK
    val failed: Boolean get() = state == State.FAILED

    /** (재)등록 직후 또는 화면이 켜진 직후. 이때부터 다시 시간을 잰다. 상태(멈춤 여부)는 유지. */
    fun arm(nowMs: Long) { lastEventMs = nowMs }

    fun lastEventAgeMs(nowMs: Long): Long = if (lastEventMs == Long.MIN_VALUE) -1 else nowMs - lastEventMs

    fun onEvent(nowMs: Long): Action {
        lastEventMs = nowMs
        if (state == State.OK) return Action.NONE
        state = State.OK
        recoveries++
        return Action.RECOVERED
    }

    /** 1초마다 호출. watching = 화면 켜짐 && 실행 중. */
    fun check(nowMs: Long, watching: Boolean): Action {
        if (!watching || lastEventMs == Long.MIN_VALUE) return Action.NONE
        val idle = nowMs - lastEventMs
        return when (state) {
            State.OK -> if (idle > stallMs) {
                stalls++; state = State.RETRIED; lastActionMs = nowMs; Action.REREGISTER
            } else Action.NONE
            State.RETRIED -> if (nowMs - lastActionMs > stallMs) {
                failures++; state = State.FAILED; lastActionMs = nowMs; Action.REPORT_FAILED
            } else Action.NONE
            State.FAILED -> if (nowMs - lastActionMs > retryMs) {
                lastActionMs = nowMs; Action.REREGISTER
            } else Action.NONE
        }
    }

    companion object {
        const val STALL_MS = 2_500L
        const val RETRY_MS = 10_000L
    }
}

/** 초당 이벤트 수(진단 화면용). 1초 창으로 센다. */
class RateMeter {
    private var windowStartMs = Long.MIN_VALUE
    private var count = 0
    var perSec = 0f; private set
    private var lastTickMs = Long.MIN_VALUE
    fun tick(nowMs: Long) {
        if (windowStartMs == Long.MIN_VALUE) windowStartMs = nowMs
        count++
        lastTickMs = nowMs
        roll(nowMs)
    }
    /** 이벤트가 안 와도 값이 0 으로 내려가도록 주기적으로 부른다. */
    fun roll(nowMs: Long) {
        if (windowStartMs == Long.MIN_VALUE) return
        val span = nowMs - windowStartMs
        if (nowMs - lastTickMs >= 1000) {
            perSec = 0f; count = 0; windowStartMs = nowMs
        } else if (span >= 1000) {
            perSec = count * 1000f / span
            count = 0; windowStartMs = nowMs
        }
    }
}
