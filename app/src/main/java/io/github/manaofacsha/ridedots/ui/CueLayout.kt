package io.github.manaofacsha.ridedots.ui

/**
 * v0.13.0 화면 크기에 맞춘 점 배치(근거: docs/EFFICACY.md §7, 회장 지적 2026-12-02 "펼쳤을 때 좌우만 있어도 충분한가").
 *
 * - 점은 **기기 바깥 테두리**에만 둔다. 큰 화면에서 가장자리가 시선에서 멀어지는 것(폰 5~7° → 펼친 폴드 9~12° → 태블릿 17~23°)은
 *   주변시 자극이라 오히려 유리하다(Brandt 등 1973; Qiu 등 2026 "작은 화면은 큐가 주변시까지 못 뻗는다").
 *   접히는 선·창 나누기 경계에는 두지 않는다 — 글 바로 옆에서 움직이는 요소는 오히려 멀미를 키웠다(Hanau & Popescu 2017).
 * - 효과를 좌우하는 것은 위치보다 **자극 면적**이다(Post 1988). 그래서 큰 화면(가장 짧은 변 ≥ 600dp)에서는 좌우에 더해
 *   **위·아래 테두리**에도 점을 둔다(설정에서 끌 수 있음 — 읽기에 거슬리면).
 * - 큰 화면은 보통 더 멀리 두고 본다(폰 약 30cm, 태블릿 약 40cm [추정]). 점 크기·이동 폭을 [LARGE_SCALE] 배로 키워
 *   눈에 보이는 각도를 폰과 비슷하게 맞춘다(30→40cm 이면 1.33 배가 같은 각도, 조금 보수적으로 1.25 [추정]).
 */
object CueLayout {
    enum class Edge(val tag: String) { LEFT("L"), RIGHT("R"), TOP("T"), BOTTOM("B") }

    data class Plan(val edges: List<Edge>, val scale: Float) {
        val frame: Boolean get() = Edge.TOP in edges
    }

    const val LARGE_SW_DP = 600
    const val LARGE_SCALE = 1.25f

    /** [smallestWidthDp] = 화면의 가장 짧은 변(dp, 회전해도 같음). [frameDots] = 설정 '큰 화면에서 위·아래에도 점'. */
    fun plan(smallestWidthDp: Int, frameDots: Boolean): Plan {
        val large = smallestWidthDp >= LARGE_SW_DP
        val edges = if (large && frameDots) listOf(Edge.LEFT, Edge.RIGHT, Edge.TOP, Edge.BOTTOM) else listOf(Edge.LEFT, Edge.RIGHT)
        return Plan(edges, if (large) LARGE_SCALE else 1f)
    }

    /** 2026-12-17 XR 시제품: 창 하나(XrCueView)의 위·아래 가장자리, 크기는 큰 화면 배율. */
    fun planXr(): Plan = Plan(listOf(Edge.TOP, Edge.BOTTOM), LARGE_SCALE)

    /** 위·아래 띠의 점 개수: 좌우 줄과 같은 간격이 되게(화면 높이에 [dotCount] 개 → 같은 간격으로 폭을 채움). */
    fun countAlong(lengthPx: Float, screenHeightPx: Float, dotCount: Int): Int =
        if (screenHeightPx <= 0f) dotCount else (dotCount * lengthPx / screenHeightPx).let { Math.round(it) }.coerceAtLeast(3)
}
