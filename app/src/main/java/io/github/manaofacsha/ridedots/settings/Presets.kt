package io.github.manaofacsha.ridedots.settings

import io.github.manaofacsha.ridedots.motion.Defaults

/**
 * 원터치 프리셋. 안드로이드 의존성 없음(JVM 테스트 대상).
 * 근거와 [추정] 여부는 docs/RESEARCH.md '프리셋' 표에 적었다.
 */
data class Preset(
    val id: String,
    val label: String,
    val description: String,
    val dotSizeDp: Int,
    val dotCount: Int,
    val opacityPct: Int,
    val sensitivityPct: Int,
    val autoHide: Boolean,
    /** 저역 필터 차단 주파수 ×10 (정수 저장용). 20 = 2.0 Hz */
    val cutoffDeciHz: Int,
    /** 인공 수평선(v0.4.0). 배·기차처럼 느리게 흔들릴 때만 근거가 있다(docs/EFFICACY.md A-4). */
    val horizon: Boolean = false,
)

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
        Preset(DEFAULT_ID, "기본 (추천)", "처음이라면 이것. 보통 크기 점, 항상 보임.",
            8, 8, 70, 100, false, defaultCutoff),
        Preset("video", "영상·게임 보기", "점을 작고 옅게 해서 덜 거슬리게.",
            6, 6, 50, 100, false, defaultCutoff),
        Preset("reading", "책·글 읽기", "글 읽기는 멀미가 가장 잘 나는 활동이라 점을 조금 더 많이.",
            8, 10, 65, 100, false, defaultCutoff),
        Preset("citybus", "시내버스", "출발·정차가 잦고 거칠어서 민감도를 낮춤.",
            8, 8, 70, 80, false, defaultCutoff),
        Preset("highway", "고속도로", "가속이 작고 커브가 길어서 민감도를 높임.",
            8, 8, 70, 150, false, defaultCutoff),
        Preset("sensitive", "멀미가 심한 편", "더 크고 진하고 민감하게.",
            12, 10, 80, 130, false, defaultCutoff),
        Preset("trainboat", "기차·배", "느리고 큰 흔들림용. 아주 민감하게, 더 부드럽게, 수평선 표시(배에서 연구된 방법, 기차는 근거 미확인).",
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
