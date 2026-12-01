package io.github.manaofacsha.ridedots.ui

/**
 * 홈 화면이 보여 줄 상태·알림 카드를 고르는 순수 로직(안드로이드 의존 없음, JVM 테스트 대상).
 * 설계: docs/UX.md 4.2 · 레드팀 반영(알림 카드 우선순위, 탑승 중 업데이트 설치 숨김, 상태 깜빡임 억제).
 */
enum class HomeStatus(val major: Boolean) {
    NO_PERMISSION(true),
    OFF(true),
    SENSOR_PROBLEM(true),
    HIDDEN_COMPARISON(true),
    /** 아래 셋은 켜진 동안 자주 바뀌는 '작은' 상태: 낭독하지 않고, 몇 초 이어져야 화면에 반영 */
    AUTO_HIDDEN(false),
    RESTING(false),
    MOVING(false),
}

enum class NoticeKind { PROBLEM, NOTIF_OFF, BATTERY_OFF, SURVEY, UPDATE_READY, UPDATE_AFTER_RIDE }

data class HomeInputs(
    val hasOverlay: Boolean,
    val running: Boolean,
    val research: Boolean = false,
    val showCues: Boolean = true,
    val sensorStalled: Boolean = false,
    val screenOn: Boolean = true,
    val active: Boolean = true,
    val resting: Boolean = false,
    /** 서비스가 남긴 마지막 문제(시작 실패 등). 꺼져 있을 때만 카드로 보임 */
    val lastProblem: String? = null,
    val notifBlocked: Boolean = false,
    /** 백그라운드 실행(배터리 최적화 제외)이 허용되지 않음 → 화면을 보는 중에도 점이 굳을 수 있다 */
    val batteryRestricted: Boolean = false,
    val pendingSurveys: Int = 0,
    val updateReadyName: String? = null,
)

object HomeModel {
    fun status(i: HomeInputs): HomeStatus = when {
        !i.running && !i.hasOverlay -> HomeStatus.NO_PERMISSION
        !i.running -> HomeStatus.OFF
        i.research && !i.showCues -> HomeStatus.HIDDEN_COMPARISON
        i.sensorStalled && i.screenOn -> HomeStatus.SENSOR_PROBLEM
        !i.active -> HomeStatus.AUTO_HIDDEN
        i.resting -> HomeStatus.RESTING
        else -> HomeStatus.MOVING
    }

    /**
     * 한 번에 하나만: 지난 문제 > 알림 꺼짐 > 백그라운드 실행 안 됨 > 설문 대기 > 업데이트.
     * 권한 없음·센서 문제는 상태 카드와 주 버튼이 이미 말하므로 카드를 겹쳐 띄우지 않는다(홈을 스크롤 없이 유지).
     */
    fun notice(i: HomeInputs): NoticeKind? = when {
        !i.hasOverlay && !i.running -> null
        !i.running && i.lastProblem != null -> NoticeKind.PROBLEM
        i.notifBlocked -> NoticeKind.NOTIF_OFF
        i.batteryRestricted -> NoticeKind.BATTERY_OFF
        !i.running && i.pendingSurveys > 0 -> NoticeKind.SURVEY
        i.updateReadyName != null && i.running -> NoticeKind.UPDATE_AFTER_RIDE
        i.updateReadyName != null -> NoticeKind.UPDATE_READY
        else -> null
    }
}

/**
 * 작은 상태(움직임/쉼/숨김)는 신호등·서행에서 몇 초마다 바뀔 수 있어 그대로 보이면 카드가 깜빡인다.
 * 새 작은 상태가 [holdMs] 이상 이어질 때만 바꾼다. 큰 상태(꺼짐·문제 등)는 바로 바꾼다.
 */
class StatusSmoother(private val holdMs: Long = 3_000L) {
    var shown: HomeStatus? = null
        private set
    private var candidate: HomeStatus? = null
    private var candidateSince = 0L

    fun update(raw: HomeStatus, nowMs: Long): HomeStatus {
        val cur = shown
        if (cur == null || raw.major || cur.major) {
            shown = raw; candidate = null
            return raw
        }
        if (raw == cur) { candidate = null; return cur }
        if (raw != candidate) { candidate = raw; candidateSince = nowMs }
        if (nowMs - candidateSince >= holdMs) { shown = raw; candidate = null }
        return shown!!
    }
}
