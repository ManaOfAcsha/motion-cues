package io.github.manaofacsha.ridedots.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * 화면 한쪽 가장자리(주변시 영역)의 좁은 띠 창에 점 두 줄을 그린다.
 *
 * v0.2.0: 화면 전체를 덮는 창 하나 → 좌우 가장자리 띠 창 두 개. 화면 전체를 덮으면 다른 앱이 모든 터치를
 * '가려진 화면 위 터치'로 받아, 은행·결제 앱이나 설치 확인 버튼처럼 이를 거부하는 버튼이 눌리지 않을 수 있었다.
 * 점은 흰 테두리가 있는 어두운 원이라 밝은 화면·어두운 화면 모두에서 보인다. 이 뷰는 터치를 받지 않는다.
 */
class DotsOverlayView(context: Context, private val rightSide: Boolean) : View(context) {
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE }

    var dotSizeDp = 8
        set(v) { field = v; invalidate() }
    var dotCount = 8
        set(v) { field = v; invalidate() }

    /** 정규화된 오프셋(-1..1) */
    private var offX = 0f
    private var offY = 0f
    /** 0..1 (자동 숨김·손 움직임 억제) */
    private var fade = 1f

    fun setOffset(x: Float, y: Float) {
        // 0.5px 미만 변화는 다시 그리지 않는다(v0.2.2: 센서 잡음 때문에 정차 중에도 초당 50번 다시 그려 배터리를 썼다).
        val density = resources.displayMetrics.density
        if (kotlin.math.abs(x - offX) * MAX_SHIFT_X_DP * density < 0.5f &&
            kotlin.math.abs(y - offY) * MAX_SHIFT_Y_DP * density < 0.5f
        ) return
        offX = x; offY = y
        if (fade > 0f) postInvalidateOnAnimation()
    }

    fun setFade(value: Float) {
        val v = value.coerceIn(0f, 1f)
        if (v != fade) { fade = v; postInvalidateOnAnimation() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attachedCount++
    }

    override fun onDetachedFromWindow() {
        attachedCount--
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        if (fade <= 0f) return
        // 접이식 기기에서 화면이 바뀌면 밀도도 바뀌므로 매번 읽는다.
        val density = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = dotSizeDp * density / 2f
        val spacing = h / dotCount
        val maxShiftY = minOf(spacing * 0.8f, MAX_SHIFT_Y_DP * density)
        val dx = offX * MAX_SHIFT_X_DP * density
        val dy = offY * maxShiftY
        val alpha = (255 * fade).toInt().coerceIn(0, 255)
        fill.alpha = alpha
        ring.alpha = alpha
        ring.strokeWidth = maxOf(1f, r * 0.25f)
        val inner = INNER_DP * density
        val outer = OUTER_DP * density
        val columns = if (rightSide) floatArrayOf(w - inner, w - outer) else floatArrayOf(inner, outer)
        for ((ci, cx) in columns.withIndex()) {
            val stagger = if (ci % 2 == 1) spacing / 2f else 0f
            // 위아래로 한 칸씩 더 그려 이동해도 빈 곳이 생기지 않게 한다
            for (i in -1..dotCount) {
                val cy = (i + 0.5f) * spacing + stagger + dy
                if (cy < -r || cy > h + r) continue
                val x = cx + dx
                canvas.drawCircle(x, cy, r, fill)
                canvas.drawCircle(x, cy, r, ring)
            }
        }
    }

    companion object {
        /** 지금 화면에 붙어 있는 점 창 수(진단용, 메인 스레드). 정상은 0(꺼짐) 또는 2(켜짐). 그보다 많으면 옛 창이 남은 것. */
        @Volatile var attachedCount = 0
            private set

        const val INNER_DP = 14f
        const val OUTER_DP = 36f
        /** 좌우 최대 이동. v0.1.0 은 56dp 까지 움직여 한쪽 점이 화면 밖으로 사라지고 반대쪽은 본문을 가렸다. */
        const val MAX_SHIFT_X_DP = 24f
        const val MAX_SHIFT_Y_DP = 56f
        const val MAX_DOT_DP = 16f

        /** 띠 창 너비(dp): 바깥 줄 + 최대 이동 + 최대 반지름 + 여유 */
        val STRIP_WIDTH_DP: Float get() = OUTER_DP + MAX_SHIFT_X_DP + MAX_DOT_DP / 2f + 4f
    }
}
