package io.github.manaofacsha.ridedots.motion

/**
 * 센서 한 샘플 → 화면에 그릴 점 상태. CueService.onSensorChanged 의 계산을 안드로이드 없이 옮겨 와
 * 몇 시간짜리 주행도 JVM 시뮬레이션으로 검증할 수 있게 했다(v0.2.2).
 */
data class CueFrame(
    /** 점 오프셋(-1..1). 손 움직임 중에는 제자리 유지 */
    val offX: Float,
    val offY: Float,
    /** 0..1 최종 진하기(자동 숨김·쉼 반영). v0.3.2 부터 손 움직임은 진하기에 영향 없음 */
    val fade: Float,
    /** 필터 후 수평 가속 크기(m/s²) */
    val accel: Float,
    /** 가속 입력을 잠깐 무시하고 점을 제자리에 두는 중(짧은 회전 포함) */
    val handHold: Boolean,
    /** 손으로 폰을 움직이는 중으로 확정(기준 이상 회전이 연속) */
    val handMoving: Boolean,
    /** 자동 숨김 판단상 보여야 하는지 */
    val active: Boolean,
    /** 보이는 중이지만 조용한 '쉼' 상태인지 — 정차·등속에서 점이 거의 안 움직이는 게 정상임을 화면 문구로 알려 준다(점 진하기는 그대로, v0.4.0) */
    val resting: Boolean,
    /** '움직임 확인' 모드 중인지 */
    val testing: Boolean,
) {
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

    var last: CueFrame = CueFrame(0f, 0f, 0f, 0f, false, false, false, false, false)
        private set

    fun onGyro(rateRadS: Float, nowMs: Long) = guard.onGyro(rateRadS, nowMs)

    private class Pending(val linear: Vec3, val gravity: Vec3, val rotation: Int, val timestampNs: Long, val atMs: Long)
    /** 가속 샘플을 INPUT_DELAY_MS 만큼 붙잡아 두는 버퍼(손 회전 시작 직전 샘플을 되돌아가 버리기 위해). */
    private val pending = ArrayDeque<Pending>()

    /** 센서를 다시 붙였을 때(화면 켜짐·감시견 재등록): 필터만 초기화, 보임 상태는 유지. */
    fun resetFilters() { processor.reset(); pending.clear() }

    fun onAccel(linear: Vec3, gravity: Vec3, rotation: Int, timestampNs: Long, nowMs: Long): CueFrame {
        val testing = nowMs <= testUntilMs
        val guarded = hasGyro && !testing
        val handMoving = guarded && guard.handMovingAt(nowMs)
        // 회전 가짜 가속(접선 성분 r·dω/dt)은 회전 속도보다 먼저 커져, 자이로 기준을 넘었을 땐 이미 몇 샘플이 들어와 있다.
        // 그래서 가속을 INPUT_DELAY_MS 늦게 반영하고, 그 사이 빠른 회전이 시작되면 붙잡아 둔 샘플까지 버린다.
        pending.addLast(Pending(linear, gravity, rotation, timestampNs, nowMs))
        while (pending.size > MAX_PENDING) pending.removeFirst()
        var hold = false
        var off = processor.toOffset(processor.lastRide)
        while (pending.isNotEmpty() && nowMs - pending.first().atMs >= INPUT_DELAY_MS) {
            val s = pending.removeFirst()
            hold = guarded && guard.holdingAt(s.atMs)
            off = if (hold) processor.hold(s.timestampNs, if (guard.handMovingAt(s.atMs)) HAND_RELAX_TAU_SEC else 0f)
            else processor.process(s.linear, s.gravity, s.rotation, s.timestampNs)
        }
        // 지금 이 순간 회전 중이면(버퍼 속 샘플은 곧 버려질 것) 자동 숨김·쉼 판단도 멈춘다.
        if (guarded && guard.holdingAt(nowMs)) hold = true
        val mag = processor.lastRide.magnitude
        // v0.4.0: '움직일 때만 보이기'를 켠 경우, 사람이 폰을 손에 들고 움직이면(손 움직임 확정) 점을 보이게 깨운다.
        // 전에는 숨김 중 폰을 흔들어도 가속을 버리느라 점이 안 떠서 '흔들면 사라지고 가만히 두면 뜬다'처럼 보였다.
        if (autoHideEnabled && handMoving) autoHide.poke(nowMs)
        // 손 움직임 중에는 가속 값을 믿을 수 없으므로 자동 숨김 판단을 '그대로 둔다'(꺼지게 하지 않음).
        val active = testing || !autoHideEnabled ||
            (if (hold) autoHide.isActive(nowMs) else autoHide.update(mag, nowMs))
        // 쉼: 보이는 중인데 REST_AFTER_MS 넘게 조용함 — 화면 상태 문구에만 쓴다. v0.4.0 부터 점을 옅게 하지 않는다
        // (회장 제보 2026-12-01: 점이 옅어지거나 사라지면 '꺼졌다'로 보이고, '계속 떠 있는 게 좋다').
        if (!hold) {
            if (mag >= autoHide.threshold) quietSinceMs = Long.MIN_VALUE
            else if (quietSinceMs == Long.MIN_VALUE) quietSinceMs = nowMs
        }
        val resting = !testing && active && quietSinceMs != Long.MIN_VALUE && nowMs - quietSinceMs >= REST_AFTER_MS
        // 진하기가 0 이 되는 유일한 경우 = 사용자가 고른 '움직일 때만 보이기'가 조용함 30초를 보고 숨길 때.
        val target = if (active) 1f else 0f
        val dt = if (lastFrameMs == Long.MIN_VALUE) 0f else ((nowMs - lastFrameMs).coerceIn(0L, 500L)) / 1000f
        lastFrameMs = nowMs
        // v0.3.2: 손 움직임은 진하기에 곱하지 않는다 — 폰을 살짝 기울여도 점이 사라지던 문제(회장 제보 2026-12-01).
        val fade = fader.update(target, dt)
        last = CueFrame(off.x, off.y, fade, mag, hold, handMoving, active, resting, testing)
        return last
    }

    companion object {
        const val REST_AFTER_MS = 3_000L
        /** 손 움직임이 길어질 때 점이 가운데로 돌아오는 시간 상수(초). 갑자기 튀지 않을 만큼 느리게 [추정]. */
        const val HAND_RELAX_TAU_SEC = 1.5f
        /**
         * 가속 반영 지연(ms). 저역 필터 지연(약 80 ms)에 더해진다. 흔들기 시작 때 점이 튀는 것과 반응 속도의 절충 [추정]:
         * 시뮬레이션에서 0 이면 흔들기 시작에 점이 약 34% 튀고, 60 이면 1% 미만.
         */
        const val INPUT_DELAY_MS = 60L
        private const val MAX_PENDING = 64
    }
}

/**
 * 센서 감시견(v0.2.2, v0.6.2 단계 확장): 화면이 켜져 있는데 STALL_MS 넘게 점 계산용 센서 샘플이 오지 않으면
 * ① 센서 다시 등록(REREGISTER) → ② 포그라운드 서비스 다시 알림 + 다른 지연값으로 재등록(REREGISTER_ALT)
 * → ③ 실패 알림 '누르면 다시 시작'(REPORT_FAILED, 이때도 재등록) → 이후 RETRY_MS 마다 ①·② 번갈아 재시도.
 * 샘플이 다시 오면 RECOVERED. 멈춘 동안 서비스는 점을 숨긴다(멈춘 점을 '정상'처럼 보여 주지 않게).
 */
class SensorWatchdog(val stallMs: Long = STALL_MS, val retryMs: Long = RETRY_MS) {
    enum class Action { NONE, REREGISTER, REREGISTER_ALT, REPORT_FAILED, RECOVERED }
    private enum class State { OK, RETRIED, ESCALATED, FAILED }

    private var state = State.OK
    private var lastEventMs = Long.MIN_VALUE
    private var lastActionMs = 0L
    private var slowRetries = 0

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
        slowRetries = 0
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
                state = State.ESCALATED; lastActionMs = nowMs; Action.REREGISTER_ALT
            } else Action.NONE
            State.ESCALATED -> if (nowMs - lastActionMs > stallMs) {
                failures++; state = State.FAILED; lastActionMs = nowMs; Action.REPORT_FAILED
            } else Action.NONE
            State.FAILED -> if (nowMs - lastActionMs > retryMs) {
                lastActionMs = nowMs; slowRetries++
                if (slowRetries % 2 == 0) Action.REREGISTER_ALT else Action.REREGISTER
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
