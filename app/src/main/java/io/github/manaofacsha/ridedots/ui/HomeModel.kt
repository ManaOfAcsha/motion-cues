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
    /** v0.8.0 점은 시스템 것, RideDots 는 예보만 */
    FORECAST_ONLY(true),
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
    /** v0.8.0 '점은 시스템 것 쓰고 예보만' — 다른 앱 위 표시 권한이 필요 없다 */
    val systemDots: Boolean = false,
)

/** v0.9.0 홈 맨 위 시작/정지 토글 카드. 누르면 하는 일(action)과 지금 상태(status)를 한 카드에. */
enum class ToggleAction { START, PERMISSION, STOP }
enum class ToggleTone { YELLOW, LIME, SKY, PINK }
data class ToggleCard(
    val action: ToggleAction,
    val tone: ToggleTone,
    val title: String,
    val sub: String,
    /** 켜진 동안만: 지금 상태 한 줄 + 설명 */
    val statusTitle: String? = null,
    val statusBody: String? = null,
)

/** v0.8.0 홈 맨 위 새 버전 배너 */
data class UpdateBanner(val text: String, val installNow: Boolean)

object HomeModel {
    fun status(i: HomeInputs): HomeStatus = when {
        !i.running && !i.hasOverlay && !i.systemDots -> HomeStatus.NO_PERMISSION
        !i.running -> HomeStatus.OFF
        i.systemDots -> HomeStatus.FORECAST_ONLY
        i.research && !i.showCues -> HomeStatus.HIDDEN_COMPARISON
        i.sensorStalled && i.screenOn -> HomeStatus.SENSOR_PROBLEM
        !i.active -> HomeStatus.AUTO_HIDDEN
        i.resting -> HomeStatus.RESTING
        else -> HomeStatus.MOVING
    }

    /**
     * 한 번에 하나만: 지난 문제 > 알림 꺼짐 > 백그라운드 실행 안 됨 > 설문 대기.
     * v0.8.0: 새 버전은 이 카드가 아니라 맨 위 배너([banner])로 — 다른 카드에 밀려 안 보이던 문제(회장 지시 2026-12-01).
     * 권한 없음·센서 문제는 상태 카드와 주 버튼이 이미 말하므로 카드를 겹쳐 띄우지 않는다(홈을 스크롤 없이 유지).
     */
    fun notice(i: HomeInputs): NoticeKind? = when {
        !i.hasOverlay && !i.running && !i.systemDots -> null
        !i.running && i.lastProblem != null -> NoticeKind.PROBLEM
        i.notifBlocked -> NoticeKind.NOTIF_OFF
        i.batteryRestricted -> NoticeKind.BATTERY_OFF
        !i.running && i.pendingSurveys > 0 -> NoticeKind.SURVEY
        else -> null
    }

    /**
     * v0.9.0 토글 카드 글·색. 꺼짐은 '시작'(행동)이 제목, 켜짐은 '켜져 있어요 · 누르면 정지' + 실시간 상태.
     * 색 + 아이콘(재생/자물쇠/정지) + 글 3중 구분. 센서 문제만 분홍(주의), 움직임 라임, 그 밖에 켜짐은 하늘.
     */
    fun toggle(i: HomeInputs, status: HomeStatus): ToggleCard = when (status) {
        HomeStatus.NO_PERMISSION -> ToggleCard(ToggleAction.PERMISSION, ToggleTone.YELLOW, "권한 켜고 시작",
            "'다른 앱 위에 표시'를 켜야 점이 보여요. 누르면 설정이 열려요 → RideDots 켜기 → 뒤로 가기")
        HomeStatus.OFF -> ToggleCard(ToggleAction.START, ToggleTone.YELLOW, "시작",
            if (i.systemDots) "차에 타면 누르세요 · 멀미 예보만 켜져요" else "차에 타면 누르세요 · 화면 가장자리에 점이 떠요")
        else -> {
            val (tone, t, b) = when (status) {
                HomeStatus.SENSOR_PROBLEM -> Triple(ToggleTone.PINK, "⚠ 센서 신호가 멈췄어요", "다시 켜는 중이에요. 오래가면 도움말 탭의 진단을 열어 주세요.")
                HomeStatus.FORECAST_ONLY -> Triple(ToggleTone.SKY, "예보만 하는 중", "점은 휴대폰 자체 기능(시스템)을 쓰세요.")
                HomeStatus.HIDDEN_COMPARISON -> Triple(ToggleTone.SKY, "기록 중 · 이번엔 점 숨김", "비교용 탑승이라 점이 안 보이는 게 정상이에요. 그대로 타 주세요.")
                HomeStatus.AUTO_HIDDEN -> Triple(ToggleTone.SKY, "조용해서 점 숨김", "30초 넘게 흔들림이 없어 숨겼어요. 움직이면 다시 보여요.")
                HomeStatus.RESTING -> Triple(ToggleTone.SKY, "쉬는 중", "정차·등속이라 점이 거의 안 움직여요. 정상이에요.")
                else -> Triple(ToggleTone.LIME, "움직임 따라가는 중", "다른 앱을 써도 화면 가장자리에 점이 보여요.")
            }
            ToggleCard(ToggleAction.STOP, tone, "켜져 있어요", "누르면 정지", t, b)
        }
    }

    /** 새 버전이 받아져 있으면 홈 맨 위 배너. 타는 중에는 설치하지 않는다(누르면 안내만). */
    fun banner(i: HomeInputs): UpdateBanner? {
        val v = i.updateReadyName ?: return null
        return if (i.running) UpdateBanner("새 버전 $v 준비됨 — 내려서 '정지'한 뒤 설치해요", false)
        else UpdateBanner("새 버전 $v — 누르면 설치", true)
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
