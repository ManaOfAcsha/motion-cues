package io.github.manaofacsha.ridedots.ui

/**
 * 2026-12-17 XR: 앱 창(main panel)을 옮기거나 키웠을 때 점 줄이 앱 창을 덮지 않게 위·아래 띠를 다시 계산한다.
 *
 * 에뮬레이터에서 확인한 것(docs/research/xr_poc_2026-12.md §11):
 *  - 점 창(화면 전체 오버레이 하나)은 만들어질 때의 자리·크기에 **고정**된다. 앱 창을 키우거나 옮겨도 따라오지 않는다.
 *  - 점 창 평면의 가로 폭 ≈ 점 창이 생길 때의 앱 창 폭(기본 1024×640dp 창에서 실측). → 오버레이 px / 앱 창 px = 오버레이 폭 / 그때 앱 창 폭 [추정].
 *  - 점은 앱 창 **앞에** 그려진다. 겹치면 글을 가린다 → 자리가 없으면 그 줄은 그리지 않는다.
 * 폰·정보 없음(null)일 때는 예전 자리 그대로(동작 변화 없음).
 */
object XrBand {
    /** 기본 자리 앱 창 가운데가 점 창 평면 가운데보다 위에 있는 정도(점 창 높이 비율) [추정 — 에뮬 캡처 실측 약 80/2558px]. */
    const val PANEL_CY_OFFSET_FRAC = -0.03f

    /** 앱 창 상태(앱 창 px · 기본 자리 기준 이동 px, 아래쪽이 +). */
    data class Panel(val wPx: Float, val hPx: Float, val dxPx: Float, val dyPx: Float)

    /** 오버레이 좌표에서 앱 창의 위·아래 끝(top, bottom). */
    fun panelSpan(overlayW: Float, overlayH: Float, panelW0Px: Float, p: Panel): Pair<Float, Float> {
        val k = overlayW / panelW0Px
        val cy = overlayH * (0.5f + PANEL_CY_OFFSET_FRAC) + p.dyPx * k
        val half = p.hPx * k / 2f
        return (cy - half) to (cy + half)
    }

    /**
     * 점 줄 4개의 y(오버레이 px). 순서 = [위 바깥, 위 안쪽, 아래 바깥, 아래 안쪽] (XrCueView 의 rows 와 같다). 그리지 않을 줄은 NaN.
     * @param inset 기본 바깥 줄 위치(가장자리에서) @param gap 바깥·안쪽 줄 간격 @param clear 줄과 앱 창 사이 최소 여유(점 반지름 + 흔들림 폭)
     */
    fun rows(h: Float, inset: Float, gap: Float, clear: Float, top: Float?, bottom: Float?): FloatArray {
        val out = floatArrayOf(inset, inset + gap, h - inset, h - inset - gap)
        if (top == null || bottom == null) return out
        // 위 띠: [0, top - clear] 안에 줄을 넣는다. 기본 자리가 들어가면 그대로.
        place(top - clear, inset, gap, clear).let { (o, i) -> out[0] = o; out[1] = i }
        // 아래 띠: 거울상. 가장자리에서 잰 거리로 계산한 뒤 뒤집는다.
        place(h - bottom - clear, inset, gap, clear).let { (o, i) -> out[2] = h - o; out[3] = h - i }
        return out
    }

    /** 가장자리에서 room 만큼 쓸 수 있을 때 (바깥, 안쪽) 줄의 가장자리 거리. 자리 없으면 NaN. */
    private fun place(room: Float, inset: Float, gap: Float, clear: Float): Pair<Float, Float> {
        val minEdge = clear // 바깥 줄도 오버레이 가장자리에서 점 크기만큼은 떨어져야 잘리지 않는다
        return when {
            room >= inset + gap -> inset to inset + gap
            // 두 줄이 들어가면 남는 구간 [minEdge, room - gap] 가운데에 바깥 줄
            room >= minEdge + gap -> ((minEdge + room - gap) / 2f).let { it to it + gap }
            // 한 줄만 들어가면 바깥 줄만, 구간 [minEdge, room] 가운데
            room >= minEdge -> (minEdge + room) / 2f to Float.NaN
            else -> Float.NaN to Float.NaN
        }
    }
}
