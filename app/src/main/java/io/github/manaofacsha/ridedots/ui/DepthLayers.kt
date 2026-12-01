package io.github.manaofacsha.ridedots.ui

/**
 * '깊이 점'(v0.8.0, 실험 옵션 — 기본은 균일한 점). 근거·한계: docs/EFFICACY.md 'D. 점 크기 다양화'.
 *
 * 한쪽 띠의 두 줄을 서로 다른 '거리'에 있는 층으로 그린다:
 *  - 가까운 층 = 화면 가장자리 줄: 크고 진하고 많이 움직인다.
 *  - 먼 층 = 안쪽(본문 쪽) 줄: 작고 옅고 적게 움직인다 — 본문 가까이는 덜 거슬리게.
 * 같은 가속에서 층별 이동량은 거리에 반비례(운동 시차): 먼 층이 가까운 층의 [FAR_DISTANCE]배 멀다고 보면 이동은 1/2.
 * 크기도 원근대로 거리에 반비례(같은 비율)라 두 단서가 서로 맞는다.
 * 상한: 가까운 층 이동은 균일한 점과 같다(더 크게 흔들지 않음), 크기는 [maxDp] 를 넘지 않는다(띠 너비 안),
 * 밝기 깜빡임 없음(진하기는 층마다 고정) — 광과민 기준(WCAG 2.3.1: 1초에 3번 넘는 번쩍임 금지)과 무관하게 안전.
 */
object DepthLayers {
    /** 먼 층이 가까운 층보다 몇 배 먼가(이동·크기 비율 = 1/이 값) */
    const val FAR_DISTANCE = 2.0f
    const val NEAR_SIZE = 1.25f
    const val FAR_ALPHA = 0.75f
    const val MIN_DP = 3f

    data class Layer(val sizeScale: Float, val shiftScale: Float, val alphaScale: Float)

    val UNIFORM = Layer(1f, 1f, 1f)
    val NEAR = Layer(NEAR_SIZE, 1f, 1f)
    val FAR = Layer(NEAR_SIZE / FAR_DISTANCE, 1f / FAR_DISTANCE, FAR_ALPHA)

    /** 줄 번호(0 = 가장자리, 1 = 안쪽) → 층 */
    fun layer(column: Int, depth: Boolean): Layer = if (!depth) UNIFORM else if (column == 0) NEAR else FAR

    /** 층의 점 지름(dp). 기본 크기 × 비율, [MIN_DP]..[maxDp] */
    fun sizeDp(baseDp: Int, l: Layer, maxDp: Float): Float = (baseDp * l.sizeScale).coerceIn(MIN_DP, maxDp)

    /** 같은 정규화 오프셋(-1..1)에서 층의 이동(px) */
    fun shiftPx(offset: Float, maxShiftPx: Float, l: Layer): Float = offset * maxShiftPx * l.shiftScale
}
