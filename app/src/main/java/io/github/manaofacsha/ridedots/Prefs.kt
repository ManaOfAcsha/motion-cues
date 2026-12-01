package io.github.manaofacsha.ridedots

import android.content.Context
import android.content.SharedPreferences

/** 설정 저장소. 값 범위가 작으므로 정수로 저장한다. */
class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences("ridedots", Context.MODE_PRIVATE)

    /** 점 지름 dp (4..16) */
    var dotSizeDp: Int
        get() = sp.getInt(K_SIZE, 8)
        set(v) = sp.edit().putInt(K_SIZE, v).apply()

    /** 한 줄에 놓이는 점 개수 (4..14) */
    var dotCount: Int
        get() = sp.getInt(K_COUNT, 8)
        set(v) = sp.edit().putInt(K_COUNT, v).apply()

    /** 진하기 % (20..80) — 안드로이드 12+ 에서 터치 통과를 위해 창 전체 불투명도는 80% 이하로 제한된다. */
    var opacityPct: Int
        get() = sp.getInt(K_OPACITY, 60)
        set(v) = sp.edit().putInt(K_OPACITY, v).apply()

    /** 민감도 % (50..200) */
    var sensitivityPct: Int
        get() = sp.getInt(K_SENS, 100)
        set(v) = sp.edit().putInt(K_SENS, v).apply()

    var autoHide: Boolean
        get() = sp.getBoolean(K_AUTOHIDE, true)
        set(v) = sp.edit().putBoolean(K_AUTOHIDE, v).apply()

    var researchEnabled: Boolean
        get() = sp.getBoolean(K_RESEARCH, false)
        set(v) = sp.edit().putBoolean(K_RESEARCH, v).apply()

    /** 연구 기록 시 이번 탑승 조건: true = 점 보이기, false = 점 숨김(비교용) */
    var researchCuesOn: Boolean
        get() = sp.getBoolean(K_COND, true)
        set(v) = sp.edit().putBoolean(K_COND, v).apply()

    var pendingSurveyId: String?
        get() = sp.getString(K_PENDING, null)
        set(v) = sp.edit().putString(K_PENDING, v).apply()

    companion object {
        const val K_SIZE = "dot_size"
        const val K_COUNT = "dot_count"
        const val K_OPACITY = "opacity"
        const val K_SENS = "sensitivity"
        const val K_AUTOHIDE = "auto_hide"
        const val K_RESEARCH = "research"
        const val K_COND = "research_cues_on"
        const val K_PENDING = "pending_survey"
    }
}
