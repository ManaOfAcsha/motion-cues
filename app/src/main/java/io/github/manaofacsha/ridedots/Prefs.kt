package io.github.manaofacsha.ridedots

import android.content.Context
import android.content.SharedPreferences
import io.github.manaofacsha.ridedots.motion.ConditionSchedule
import io.github.manaofacsha.ridedots.settings.Preset
import io.github.manaofacsha.ridedots.settings.Presets

/** 설정 저장소. 값 범위가 작으므로 정수로 저장한다. 기본값은 '기본(추천)' 프리셋과 같다. */
class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("ridedots", Context.MODE_PRIVATE)

    private val d = Presets.DEFAULT

    /** 점 지름 dp */
    var dotSizeDp: Int
        get() = sp.getInt(K_SIZE, d.dotSizeDp).coerceIn(Presets.SIZE_RANGE)
        set(v) = sp.edit().putInt(K_SIZE, v).apply()

    /** 한 줄에 놓이는 점 개수 */
    var dotCount: Int
        get() = sp.getInt(K_COUNT, d.dotCount).coerceIn(Presets.COUNT_RANGE)
        set(v) = sp.edit().putInt(K_COUNT, v).apply()

    /** 진하기 % — 안드로이드 12+ 에서 터치 통과를 위해 창 전체 불투명도는 80% 이하로 제한된다. */
    var opacityPct: Int
        get() = sp.getInt(K_OPACITY, d.opacityPct).coerceIn(Presets.OPACITY_RANGE)
        set(v) = sp.edit().putInt(K_OPACITY, v).apply()

    /** 민감도 % */
    var sensitivityPct: Int
        get() = sp.getInt(K_SENS, d.sensitivityPct).coerceIn(Presets.SENS_RANGE)
        set(v) = sp.edit().putInt(K_SENS, v).apply()

    var autoHide: Boolean
        get() = sp.getBoolean(K_AUTOHIDE, d.autoHide)
        set(v) = sp.edit().putBoolean(K_AUTOHIDE, v).apply()

    /** 저역 필터 차단 주파수 ×10 (프리셋이 정한다. 화면에는 '부드러움'으로 노출하지 않음) */
    var cutoffDeciHz: Int
        get() = sp.getInt(K_CUTOFF, d.cutoffDeciHz).coerceIn(Presets.CUTOFF_RANGE)
        set(v) = sp.edit().putInt(K_CUTOFF, v).apply()

    /** 인공 수평선 표시(v0.4.0, 기차·배 프리셋에서 켬) */
    var horizon: Boolean
        get() = sp.getBoolean(K_HORIZON, d.horizon)
        set(v) = sp.edit().putBoolean(K_HORIZON, v).apply()

    /** 마지막으로 고른 프리셋 id 또는 'custom'. 값이 직접 바뀌면 currentPresetId() 가 custom 을 돌려준다. */
    fun currentPresetId(): String =
        Presets.match(dotSizeDp, dotCount, opacityPct, sensitivityPct, autoHide, cutoffDeciHz, horizon)

    fun applyPreset(p: Preset) {
        sp.edit()
            .putInt(K_SIZE, p.dotSizeDp).putInt(K_COUNT, p.dotCount)
            .putInt(K_OPACITY, p.opacityPct).putInt(K_SENS, p.sensitivityPct)
            .putBoolean(K_AUTOHIDE, p.autoHide).putInt(K_CUTOFF, p.cutoffDeciHz)
            .putBoolean(K_HORIZON, p.horizon)
            .apply()
    }

    /**
     * v0.4.0 업데이트 한 번만: v0.3.x 의 '움직일 때만 보이기' 프리셋(기본·영상·고속도로)을 그대로 쓰던 사람은 '항상 보임'으로 옮긴다.
     * 사용자가 직접 바꾼 값(직접 설정)은 건드리지 않는다.
     */
    fun migrate() {
        if (sp.getBoolean(K_MIGRATED_040, false)) return
        val e = sp.edit().putBoolean(K_MIGRATED_040, true)
        if (sp.contains(K_AUTOHIDE) && autoHide &&
            listOf(dotSizeDp, dotCount, opacityPct, sensitivityPct, cutoffDeciHz) in Presets.OLD_AUTOHIDE_PRESETS
        ) e.putBoolean(K_AUTOHIDE, false)
        e.apply()
    }

    /** v0.6.0 탈것 자동 인식: 기차·배로 보이면 점을 그에 맞게(기차·배 설정) 잠시 바꾼다. 차 밖에선 게이지 멈춤은 항상. */
    var autoContext: Boolean
        // v0.6.1: 실제 탑승 검증 전까지 기본 꺼짐(승용차를 기차·배로 오인한 사례 — 회장 제보 2026-12-01).
        get() = sp.getBoolean(K_AUTO_CTX, false)
        set(v) = sp.edit().putBoolean(K_AUTO_CTX, v).apply()

    var researchEnabled: Boolean
        get() = sp.getBoolean(K_RESEARCH, false)
        set(v) = sp.edit().putBoolean(K_RESEARCH, v).apply()

    /**
     * 연구 기록 조건 배정: true = 앱이 무작위 블록으로 정함(권장), false = 직접 고름.
     */
    var researchRandomize: Boolean
        get() = sp.getBoolean(K_RANDOMIZE, true)
        set(v) = sp.edit().putBoolean(K_RANDOMIZE, v).apply()

    /** 직접 고름 모드의 조건: true = 점 보이기, false = 점 숨김(비교용) */
    var researchCuesOn: Boolean
        get() = sp.getBoolean(K_COND, true)
        set(v) = sp.edit().putBoolean(K_COND, v).apply()

    /** 무작위 블록에서 다음 탑승 조건 미리 보기(소비하지 않음). */
    fun peekNextCondition(): Boolean {
        val q = ConditionSchedule.decode(sp.getString(K_SCHEDULE, null))
        return q.firstOrNull() ?: ensureSchedule().first()
    }

    private fun ensureSchedule(): List<Boolean> {
        var q = ConditionSchedule.decode(sp.getString(K_SCHEDULE, null))
        if (q.isEmpty()) {
            q = ConditionSchedule.newBlock(kotlin.random.Random(System.nanoTime()))
            sp.edit().putString(K_SCHEDULE, ConditionSchedule.encode(q)).apply()
        }
        return q
    }

    /** 무작위 블록에서 이번 탑승 조건을 꺼낸다. 반환: (조건, 일련번호) */
    fun takeNextCondition(): Pair<Boolean, Int> {
        val q = ensureSchedule()
        val idx = sp.getInt(K_SCHEDULE_IDX, 0) + 1
        sp.edit().putString(K_SCHEDULE, ConditionSchedule.encode(q.drop(1))).putInt(K_SCHEDULE_IDX, idx).apply()
        return Pair(q.first(), idx)
    }

    /** 시작에 실패한 탑승의 배정을 큐 앞으로 되돌린다. */
    fun returnCondition(cond: Boolean) {
        val q = ConditionSchedule.decode(sp.getString(K_SCHEDULE, null))
        val idx = (sp.getInt(K_SCHEDULE_IDX, 0) - 1).coerceAtLeast(0)
        sp.edit().putString(K_SCHEDULE, ConditionSchedule.encode(listOf(cond) + q)).putInt(K_SCHEDULE_IDX, idx).apply()
    }

    /** 연구 기록을 지울 때 배정 순서도 처음부터 다시. */
    fun resetSchedule() { sp.edit().remove(K_SCHEDULE).remove(K_SCHEDULE_IDX).apply() }

    /** 설문을 기다리는 탑승 id 목록(오래된 것 먼저). v0.1.0 은 1개만 저장해 연속 탑승 시 앞 설문이 사라졌다. */
    var pendingSurveyIds: List<String>
        get() {
            val legacy = sp.getString(K_PENDING_LEGACY, null)
            val list = sp.getString(K_PENDING, "").orEmpty().split(',').filter { it.isNotBlank() }
            return if (legacy != null && legacy !in list) listOf(legacy) + list else list
        }
        set(v) = sp.edit().putString(K_PENDING, v.distinct().takeLast(20).joinToString(",")).remove(K_PENDING_LEGACY).apply()

    fun addPendingSurvey(id: String) { pendingSurveyIds = pendingSurveyIds + id }
    fun removePendingSurvey(id: String) { pendingSurveyIds = pendingSurveyIds - id }

    /** 진행 중 탑승의 중간 저장(프로세스가 강제 종료돼도 다음 실행 때 복구). CSV 한 줄(헤더 순서). */
    var openSessionRow: String?
        get() = sp.getString(K_OPEN, null)
        set(v) { sp.edit().apply { if (v == null) remove(K_OPEN) else putString(K_OPEN, v) }.commit() }

    var notifRequested: Boolean
        get() = sp.getBoolean(K_NOTIF_ASKED, false)
        set(v) = sp.edit().putBoolean(K_NOTIF_ASKED, v).apply()

    /** 첫 실행 안내(온보딩)를 끝냈거나 건너뛰었는지 (v0.3.0) */
    var onboardingDone: Boolean
        get() = sp.getBoolean(K_ONBOARDED, false)
        set(v) = sp.edit().putBoolean(K_ONBOARDED, v).apply()

    companion object {
        const val K_SIZE = "dot_size"
        const val K_COUNT = "dot_count"
        const val K_OPACITY = "opacity"
        const val K_SENS = "sensitivity"
        const val K_AUTOHIDE = "auto_hide"
        const val K_CUTOFF = "cutoff_dhz"
        const val K_RESEARCH = "research"
        const val K_RANDOMIZE = "research_randomize"
        const val K_COND = "research_cues_on"
        const val K_SCHEDULE = "research_schedule"
        const val K_SCHEDULE_IDX = "research_schedule_idx"
        const val K_PENDING_LEGACY = "pending_survey"
        const val K_PENDING = "pending_surveys"
        const val K_OPEN = "open_session"
        const val K_NOTIF_ASKED = "notif_asked"
        const val K_ONBOARDED = "onboarding_done"
        const val K_HORIZON = "horizon"
        const val K_MIGRATED_040 = "migrated_040"
        const val K_AUTO_CTX = "auto_context"

        /** 바뀌면 실행 중인 점 표시에 바로 반영해야 하는 키 */
        val VISUAL_KEYS = setOf(K_SIZE, K_COUNT, K_OPACITY, K_SENS, K_AUTOHIDE, K_CUTOFF, K_HORIZON, K_AUTO_CTX)
    }
}
