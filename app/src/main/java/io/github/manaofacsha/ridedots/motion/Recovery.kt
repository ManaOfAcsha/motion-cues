package io.github.manaofacsha.ridedots.motion

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * v0.6.2 '화면 껐다 켜니 점·선이 멈춰 있다가 앱을 열면 다시 움직인다'(회장 제보 2026-12-01) 대비 회복 판단.
 * 안드로이드에 기대지 않는 순수 상태기계라 JVM 테스트로 확인한다(RecoveryScenarioTest).
 *
 * ① 화면 켜짐: 디스플레이 STATE_ON · SCREEN_ON · USER_PRESENT · 1초 점검 중 무엇이 먼저 오든 '켜짐'으로 처리하고
 *    센서 재등록 + 점 창 다시 만들기 + 필터 초기화를 한 번 한다(WAKE_DEBOUNCE_MS 안의 중복 신호는 한 번으로).
 * ② 그리기 감시: 센서 샘플은 들어오는데(점 계산은 되는데) 다시 그리기를 요청한 뒤 DRAW_STALL_MS 넘게 onDraw 가 없으면
 *    점 창을 다시 만든다. MAX_RECREATES 번 연속 실패하면 '누르면 다시 시작' 알림, 그 뒤엔 SLOW_RETRY_MS 마다 다시 시도.
 */
class RecoveryPlanner(
    val wakeDebounceMs: Long = WAKE_DEBOUNCE_MS,
    val drawStallMs: Long = DRAW_STALL_MS,
    val recreateGapMs: Long = RECREATE_GAP_MS,
    val maxRecreates: Int = MAX_RECREATES,
    val slowRetryMs: Long = SLOW_RETRY_MS,
) {
    enum class Act { REREGISTER_SENSORS, RECREATE_WINDOWS, RESET_FILTERS, NOTIFY_STUCK }

    var screenOn = true; private set
    private var lastWakeMs = Long.MIN_VALUE / 2
    private var lastRecreateMs = Long.MIN_VALUE / 2
    private var recreatesWithoutDraw = 0
    var stuckNotified = false; private set

    var wakes = 0; private set
    var drawStalls = 0; private set
    var recreates = 0; private set

    fun onScreenOff() { screenOn = false }

    /** 켜짐 신호(어느 경로든). 돌려준 동작을 모두 해야 한다. 빈 집합 = 방금 처리한 켜짐의 중복 신호. */
    fun onWake(nowMs: Long): Set<Act> {
        screenOn = true
        if (nowMs - lastWakeMs < wakeDebounceMs) return emptySet()
        lastWakeMs = nowMs
        lastRecreateMs = nowMs
        wakes++; recreates++
        return setOf(Act.RESET_FILTERS, Act.REREGISTER_SENSORS, Act.RECREATE_WINDOWS)
    }

    /** 실제로 그려졌다. 알림을 띄운 상태였으면 true(알림을 치우라는 뜻). */
    fun onDraw(): Boolean {
        recreatesWithoutDraw = 0
        if (!stuckNotified) return false
        stuckNotified = false
        return true
    }

    /** '다시 시작'(알림 누름)으로 창·센서를 새로 만들었을 때. */
    fun onManualRestart(nowMs: Long) {
        lastRecreateMs = nowMs; recreatesWithoutDraw = 0; recreates++
    }

    /**
     * 1초마다. watching = 화면 켜짐·잠금 해제됨, visible = 점이 보여야 하는 상태(진하기 > 0),
     * sensorAgeMs = 마지막 점 계산 뒤 지난 시간(-1 = 없음), pendingDrawAgeMs = 그리기를 요청했는데 아직 안 그려진 시간(-1 = 요청 없음).
     */
    fun checkDraw(nowMs: Long, watching: Boolean, visible: Boolean, sensorAgeMs: Long, pendingDrawAgeMs: Long): Act? {
        if (!watching || !visible) return null
        // 센서가 끊긴 경우는 SensorWatchdog 담당(그땐 계산할 게 없어 그리기 요청도 없다).
        if (sensorAgeMs < 0 || sensorAgeMs > SENSOR_FRESH_MS) return null
        if (pendingDrawAgeMs <= drawStallMs) return null
        val sinceRecreate = nowMs - lastRecreateMs
        if (recreatesWithoutDraw >= maxRecreates) {
            if (!stuckNotified) { stuckNotified = true; return Act.NOTIFY_STUCK }
            if (sinceRecreate < slowRetryMs) return null
        } else if (sinceRecreate < recreateGapMs) return null
        if (recreatesWithoutDraw == 0) drawStalls++
        recreatesWithoutDraw++
        lastRecreateMs = nowMs; recreates++
        return Act.RECREATE_WINDOWS
    }

    companion object {
        const val WAKE_DEBOUNCE_MS = 1_500L
        const val DRAW_STALL_MS = 2_000L
        const val RECREATE_GAP_MS = 3_000L
        const val MAX_RECREATES = 3
        const val SLOW_RETRY_MS = 30_000L
        const val SENSOR_FRESH_MS = 1_000L
    }
}

/**
 * 진단 기록(v0.6.2): 화면 꺼짐/켜짐 신호, 센서 초당 수신, 초당 그리기 횟수, 회복 동작을 최근 keepMs(30분)만 메모리에 남긴다.
 * '진단 기록 공유'로 텍스트를 보낸다. 기기 밖으로 자동 전송하지 않는다.
 */
class DiagLog(val keepMs: Long = 30 * 60_000L, val maxEntries: Int = 4_000) {
    data class Entry(val atMs: Long, val wallMs: Long, val text: String)

    private val q = ArrayDeque<Entry>()

    @Synchronized fun add(atMs: Long, wallMs: Long, text: String) {
        q.addLast(Entry(atMs, wallMs, text))
        prune(atMs)
    }

    @Synchronized fun entries(nowMs: Long): List<Entry> { prune(nowMs); return q.toList() }

    @Synchronized fun clear() = q.clear()

    private fun prune(nowMs: Long) {
        while (q.isNotEmpty() && (nowMs - q.first().atMs > keepMs || q.size > maxEntries)) q.removeFirst()
    }

    fun format(nowMs: Long, tz: TimeZone = TimeZone.getDefault()): String {
        val f = SimpleDateFormat("HH:mm:ss", Locale.US).apply { timeZone = tz }
        return entries(nowMs).joinToString("\n") { "${f.format(Date(it.wallMs))} ${it.text}" }
    }
}
