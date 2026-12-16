package io.github.manaofacsha.ridedots.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import io.github.manaofacsha.ridedots.motion.Horizon
import io.github.manaofacsha.ridedots.motion.HorizonLine

/**
 * 2026-12-17 XR 시제품: 안드로이드 XR 에서 쓰는 점 창 하나(화면 전체, 투명, 터치 통과).
 *
 * 폰처럼 띠 창 4개(RideDots-T/B/L/R)를 띄우면 XR 은 각 창을 공간에 따로 배치해, 점 줄이 앱 창을 가로지르거나
 * 양옆으로 멀리 떠 있었다(에뮬레이터 캡처 docs/research/xr_emulator_overlay.png). 그래서 XR 에서는
 * - 창은 하나만. 에뮬레이터에서 이 창 하나는 거의 정사각형 평면으로 앱 창 바로 뒤에 놓였고, 가로로는 기본 크기 앱 창(1024×640dp)과
 *   폭이 거의 같아 좌우 세로 줄은 앱 창 테두리 위를 지나갔다(캡처 02). 남는 주변 시야는 앱 창 위·아래뿐이라
 *   점은 **위·아래 가장자리 가로 줄**에만 둔다(창 높이의 [EDGE_INSET_FRAC] 안쪽).
 * - (실험, 기본 꺼짐) 지구 고정 수평선: 가운데는 비우고 양쪽 바깥 구간에만 옅은 선을 그린다(글 위를 지나가지 않게).
 */
class XrCueView(context: Context) : DotsOverlayView(context, CueLayout.Edge.LEFT) {
    /** 지구 고정 수평선(실험). 롤·절대 피치(rad). */
    private var lineOn = false
    private var lineRoll = 0f
    private var linePitch = 0f
    private val lineInk get() = horizonInk
    private val lineHalo get() = horizonHalo
    /** 디버그 빌드 전용 상태 글(센서 재생 시험용). 릴리스에서는 늘 null. */
    var debugText: String? = null
        set(v) { if (v != field) { field = v; if (fade > 0f) postInvalidateOnAnimation() } }
    private val debugPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; setShadowLayer(4f, 0f, 0f, Color.BLACK) }

    /** 이 점 창이 생길 때의 앱 창 폭(앱 창 px). 첫 앱 창 정보로 정한다 [추정 — XrBand 설명]. */
    private var panelW0: Float? = null
    private var panel: XrBand.Panel? = null
    /** 앱 창 크기·위치가 바뀌었을 때(XR). null = 정보 없음 → 기본 자리. */
    fun setPanel(p: XrBand.Panel?) {
        if (p != null && panelW0 == null) panelW0 = p.wPx
        if (p == panel) return
        panel = p
        if (fade > 0f) postInvalidateOnAnimation()
    }

    fun setHorizonLine(on: Boolean, roll: Float, pitch: Float) {
        val changed = on != lineOn ||
            kotlin.math.abs(roll - lineRoll) * (width / 2f) >= 0.5f ||
            kotlin.math.abs(pitch - linePitch) * XR_PX_PER_RAD >= 0.5f
        if (!changed) return
        lineOn = on; lineRoll = roll; linePitch = pitch
        if (fade > 0f) postInvalidateOnAnimation()
    }

    override fun drawCues(canvas: Canvas) {
        val density = resources.displayMetrics.density
        val w = width.toFloat(); val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val k = density * scale
        val alpha = (255 * fade).toInt().coerceIn(0, 255)
        if (lineOn) drawLine(canvas, w, h, density, alpha)
        debugText?.let { t ->
            debugPaint.textSize = 14f * density
            t.split(" · ").forEachIndexed { i, line -> canvas.drawText(line, w * 0.08f, h * 0.16f + i * 18f * density, debugPaint) }
        }
        // 위·아래 띠에 가로 점 줄 두 개씩(바깥 줄 = 가까운 층). 좌우 가속 → 줄을 따라 가로로, 앞뒤 가속 → 위아래로.
        val inset = h * EDGE_INSET_FRAC
        val gap = (OUTER_DP - INNER_DP) * k
        val n = CueLayout.countAlong(w, h, dotCount)
        // 앱 창이 옮겨지거나 커지면 위·아래 남는 띠에 맞춰 줄을 옮기고, 자리가 없으면 그 줄은 그리지 않는다(XrBand).
        val p = panel; val w0 = panelW0
        val span = if (p != null && w0 != null && w0 > 0f) XrBand.panelSpan(w, h, w0, p) else null
        val clear = DepthLayers.sizeDp(dotSizeDp, DepthLayers.layer(0, depth), MAX_DOT_DP) * k / 2f + MAX_SHIFT_X_DP * k
        val rows = XrBand.rows(h, inset, gap, clear, span?.first, span?.second)
        val spacing = w / n
        val maxAlong = minOf(spacing * 0.8f, MAX_SHIFT_Y_DP * k)
        for ((ri, cy0) in rows.withIndex()) {
            if (cy0.isNaN()) continue
            val layer = DepthLayers.layer(ri % 2, depth)
            val r = DepthLayers.sizeDp(dotSizeDp, layer, MAX_DOT_DP) * k / 2f
            val dx = DepthLayers.shiftPx(offX, maxAlong, layer)
            val dy = DepthLayers.shiftPx(offY, MAX_SHIFT_X_DP * k, layer)
            val a = (alpha * layer.alphaScale).toInt().coerceIn(0, 255)
            fill.alpha = a; ring.alpha = a
            ring.strokeWidth = maxOf(1f, r * 0.25f)
            val stagger = if (ri % 2 == 1) spacing / 2f else 0f
            for (i in -1..n) {
                val cx = (i + 0.5f) * spacing + stagger + dx
                if (cx < -r || cx > w + r) continue
                canvas.drawCircle(cx, cy0 + dy, r, fill)
                canvas.drawCircle(cx, cy0 + dy, r, ring)
            }
        }
    }

    private fun drawLine(canvas: Canvas, w: Float, h: Float, density: Float, alpha: Int) {
        val p = HorizonLine.place(h, lineRoll, linePitch, XR_PX_PER_RAD)
        val cx = w / 2f
        val a = (alpha * LINE_ALPHA).toInt().coerceIn(0, 255)
        lineHalo.strokeWidth = 4f * density; lineInk.strokeWidth = 2f * density
        lineHalo.alpha = a; lineInk.alpha = a
        // 가운데(앱 창이 놓이기 쉬운 곳)는 비운다: 양쪽 바깥 구간만.
        val gapHalf = w * LINE_GAP_FRAC / 2f
        for ((x0, x1) in listOf(0f to cx - gapHalf, cx + gapHalf to w)) {
            val y0 = Horizon.yAt(x0, cx, p.cy, p.roll); val y1 = Horizon.yAt(x1, cx, p.cy, p.roll)
            canvas.drawLine(x0, y0, x1, y1, lineHalo)
            canvas.drawLine(x0, y0, x1, y1, lineInk)
        }
    }

    companion object {
        /** 점 줄을 창 위·아래 가장자리에서 얼마나 안쪽에 둘지(창 높이 비율) [추정 — 에뮬레이터 캡처로 조정]. */
        const val EDGE_INSET_FRAC = 0.05f
        /** 수평선 가운데 빈 구간(창 너비 비율) [추정]. */
        const val LINE_GAP_FRAC = 0.5f
        /** 수평선 진하기(점 대비) — 옅게 [추정]. */
        const val LINE_ALPHA = 0.55f
        /** XR 화면 1 rad 당 px [추정]: 2560px 창이 시야 약 70°를 덮는다고 보고 2560 / 1.22 ≈ 2100. */
        const val XR_PX_PER_RAD = 2100f
    }
}
