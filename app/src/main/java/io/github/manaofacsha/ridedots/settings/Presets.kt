package io.github.manaofacsha.ridedots.settings

import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.motion.Defaults

/**
 * 원터치 프리셋. 안드로이드 의존성 없음(JVM 테스트 대상).
 * 근거와 [추정] 여부는 docs/RESEARCH.md '프리셋' 표에 적었다.
 */
data class Preset(
    val id: String,
    /** 이름(한국어, 영어) */
    private val name: Pair<String, String>,
    /** 설명(한국어, 영어) */
    private val desc: Pair<String, String>,
    val dotSizeDp: Int,
    val dotCount: Int,
    val opacityPct: Int,
    val sensitivityPct: Int,
    val autoHide: Boolean,
    /** 저역 필터 차단 주파수 ×10 (정수 저장용). 20 = 2.0 Hz */
    val cutoffDeciHz: Int,
    /** 인공 수평선(v0.4.0). 배·기차처럼 느리게 흔들릴 때만 근거가 있다(docs/EFFICACY.md A-4). */
    val horizon: Boolean = false,
) {
    val label: String get() = T.r(name.first, name.second)
    val description: String get() = T.r(desc.first, desc.second)
}

object Presets {
    const val CUSTOM = "custom"
    const val DEFAULT_ID = "default"

    // 슬라이더 범위 (UI 와 Prefs 가 같이 쓴다)
    val SIZE_RANGE = 4..16
    val COUNT_RANGE = 4..14
    /** 안드로이드 12+ 터치 통과 규칙 때문에 창 불투명도는 80% 이하. */
    val OPACITY_RANGE = 20..80
    val SENS_RANGE = 50..200
    val CUTOFF_RANGE = 5..40

    private val defaultCutoff = (Defaults.CUTOFF_HZ * 10).toInt()

    /**
     * v0.4.0: 모든 프리셋이 '항상 보임'(움직일 때만 보이기 끔). 점이 사라졌다 나타나면 '꺼졌다/고장'으로 보이고
     * (회장 제보 2026-12-01), 자동 숨김이 멀미를 더 줄인다는 근거는 없다. 움직일 때만 보이기는 설정에서 고를 수 있다.
     */
    val ALL: List<Preset> = listOf(
        Preset(DEFAULT_ID, "기본 (추천)" to "Default (recommended)", "처음이라면 이걸 쓰세요. 보통 크기 점이 항상 보여요." to "Start here. Medium dots, always visible.",
            8, 8, 70, 100, false, defaultCutoff),
        Preset("video", "영상, 게임 보기" to "Video and games", "점을 작고 옅게 해서 덜 거슬려요." to "Smaller, lighter dots that stay out of the way.",
            6, 6, 50, 100, false, defaultCutoff),
        Preset("reading", "책, 글 읽기" to "Reading", "글을 읽을 때 멀미가 가장 잘 나서 점을 조금 더 많이 보여요." to "Reading causes the most sickness, so a few more dots are shown.",
            8, 10, 65, 100, false, defaultCutoff),
        Preset("citybus", "시내버스" to "City bus", "출발과 정차가 잦고 거칠어서 민감도를 낮췄어요." to "Lower sensitivity for frequent, jerky starts and stops.",
            8, 8, 70, 80, false, defaultCutoff),
        Preset("highway", "고속도로" to "Highway", "가속이 작고 커브가 길어서 민감도를 높였어요." to "Higher sensitivity for gentle acceleration and long curves.",
            8, 8, 70, 150, false, defaultCutoff),
        Preset("sensitive", "멀미가 심한 편" to "Prone to sickness", "점을 더 크고 진하게, 더 민감하게 했어요." to "Bigger, darker, more sensitive dots.",
            12, 10, 80, 130, false, defaultCutoff),
        Preset("trainboat", "기차, 배" to "Train and boat",
            "느리고 큰 흔들림에 맞췄어요. 아주 민감하고 더 부드럽게 움직이며 수평선을 보여 줘요. 배에서 연구된 방법이고, 기차는 아직 근거를 확인하지 못했어요." to
                "For slow, large motion. Very sensitive and smoother, with a horizon line. Studied on boats; evidence for trains is unconfirmed.",
            8, 8, 70, 170, false, 10, horizon = true),
    )

    /** v0.3.x 까지 '움직일 때만 보이기'가 켜져 있던 프리셋 값(업데이트 때 항상 보임으로 옮기기 위해). */
    val OLD_AUTOHIDE_PRESETS: List<List<Int>> = listOf(
        listOf(8, 8, 70, 100, defaultCutoff), listOf(6, 6, 50, 100, defaultCutoff), listOf(8, 8, 70, 150, defaultCutoff),
    )

    fun byId(id: String?): Preset? = ALL.firstOrNull { it.id == id }
    val DEFAULT: Preset get() = byId(DEFAULT_ID)!!

    /** 현재 값이 어느 프리셋과 정확히 같으면 그 id, 아니면 CUSTOM. */
    fun match(size: Int, count: Int, opacity: Int, sens: Int, autoHide: Boolean, cutoffDeciHz: Int, horizon: Boolean = false): String =
        ALL.firstOrNull {
            it.dotSizeDp == size && it.dotCount == count && it.opacityPct == opacity &&
                it.sensitivityPct == sens && it.autoHide == autoHide && it.cutoffDeciHz == cutoffDeciHz && it.horizon == horizon
        }?.id ?: CUSTOM
}
