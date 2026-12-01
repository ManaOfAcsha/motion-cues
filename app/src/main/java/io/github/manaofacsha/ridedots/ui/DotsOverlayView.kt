package io.github.manaofacsha.ridedots.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * 화면 좌우 가장자리(주변시 영역)에 점 두 줄씩을 그린다.
 * 점은 흰 테두리가 있는 어두운 원이라 밝은 화면·어두운 화면 모두에서 보인다.
 * 이 뷰는 터치를 받지 않는다(창에 FLAG_NOT_TOUCHABLE).
 */
class DotsOverlayView(context: Context) : View(context) {
    private val density = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE }

    var dotSizeDp = 8
        set(v) { field = v; invalidate() }
    var dotCount = 8
        set(v) { field = v; invalidate() }

    /** 정규화된 오프셋(-1..1) */
    private var offX = 0f
    private var offY = 0f
    /** 자동 숨김용 0..1 */
    private var fade = 1f

    fun setOffset(x: Float, y: Float) {
        if (x == offX && y == offY) return
        offX = x; offY = y
        postInvalidateOnAnimation()
    }

    fun setFade(target: Float) {
        // 부드럽게 나타나고 사라지기
        val next = fade + (target - fade) * 0.15f
        val snapped = if (kotlin.math.abs(next - target) < 0.02f) target else next
        if (snapped != fade) { fade = snapped; postInvalidateOnAnimation() }
    }

    override fun onDraw(canvas: Canvas) {
        if (fade <= 0f) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = dotSizeDp * density / 2f
        val spacing = h / dotCount
        val maxShift = minOf(spacing * 0.8f, 56f * density)
        val dx = offX * maxShift
        val dy = offY * maxShift
        val alpha = (255 * fade).toInt().coerceIn(0, 255)
        fill.alpha = alpha
        ring.alpha = alpha
        ring.strokeWidth = maxOf(1f, r * 0.25f)
        val inner = 14f * density
        val outer = inner + 22f * density
        val columns = floatArrayOf(inner, outer, w - inner, w - outer)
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
}
