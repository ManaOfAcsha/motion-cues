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
open class DotsOverlayView(context: Context, val edge: CueLayout.Edge) : View(context) {
    constructor(context: Context, rightSide: Boolean) : this(context, if (rightSide) CueLayout.Edge.RIGHT else CueLayout.Edge.LEFT)
    private val rightSide = edge == CueLayout.Edge.RIGHT
    private val horizontalBand = edge == CueLayout.Edge.TOP || edge == CueLayout.Edge.BOTTOM

    /** v0.13.0 큰 화면 배율(점 크기·줄 위치·이동 폭). CueLayout 참고. */
    var scale = 1f
        set(v) { if (field != v) { field = v; invalidate() } }
    /** 위·아래 띠: 좌우 띠와 겹치는 모서리(이 폭만큼 양끝)에는 점을 그리지 않는다. */
    var cornerSkipPx = 0f
        set(v) { field = v; invalidate() }
    /** 위·아래 띠의 점 간격을 좌우 줄과 맞추려고 화면 높이(px)를 안다. */
    private var screenH = 0f
    protected val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); style = Paint.Style.FILL }
    protected val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE }

    /**
     * v0.16.0 밤·터널에 맞추기: 바깥이 잘 안 보이는 정도(0..1, 서비스가 이미 수 초~수십 초에 걸쳐 천천히 바꾼 값).
     * 테두리를 흰색 → 덜 눈부신 따뜻한 호박색으로, 속은 조금 더 어둡게 — 어두운 데서 눈부시지 않으면서 윤곽은 보이게. 0 이면 기존 색 그대로.
     */
    var lowVis = 0f
        set(v) {
            val c = v.coerceIn(0f, 1f)
            if (kotlin.math.abs(c - field) < 0.01f && !(c == 0f && field != 0f)) return
            field = c
            ring.color = mix(Color.WHITE, WARM_RING, c); horizonHalo.color = ring.color
            fill.color = mix(Color.rgb(40, 40, 40), WARM_FILL, c); horizonInk.color = fill.color
            if (fade > 0f) requestDraw()
        }

    private fun mix(a: Int, b: Int, t: Float): Int = Color.rgb(
        (Color.red(a) + (Color.red(b) - Color.red(a)) * t).toInt(),
        (Color.green(a) + (Color.green(b) - Color.green(a)) * t).toInt(),
        (Color.blue(a) + (Color.blue(b) - Color.blue(a)) * t).toInt(),
    )

    var dotSizeDp = 8
        set(v) { field = v; invalidate() }
    var dotCount = 8
        set(v) { field = v; invalidate() }
    /** v0.8.0 깊이 점(가장자리 줄 = 가까운 층, 안쪽 줄 = 먼 층). 기본 꺼짐 = 균일한 점. */
    var depth = false
        set(v) { if (field != v) { field = v; invalidate() } }

    /** 정규화된 오프셋(-1..1) */
    protected var offX = 0f
        private set
    protected var offY = 0f
        private set
    /** 0..1 (자동 숨김·쉼) */
    protected var fade = 1f
        private set

    fun setOffset(x: Float, y: Float) {
        // 0.5px 미만 변화는 다시 그리지 않는다(v0.2.2: 센서 잡음 때문에 정차 중에도 초당 50번 다시 그려 배터리를 썼다).
        val density = resources.displayMetrics.density
        if (kotlin.math.abs(x - offX) * MAX_SHIFT_X_DP * density < 0.5f &&
            kotlin.math.abs(y - offY) * MAX_SHIFT_Y_DP * density < 0.5f
        ) return
        offX = x; offY = y
        if (fade > 0f) requestDraw()
    }

    // ---- v0.6.2 그리기 감시: 다시 그리기를 요청했는데 실제 onDraw 가 오지 않는지 서비스가 본다 ----
    /** 그리기를 요청했지만 아직 안 그려진 첫 요청 시각(elapsedRealtime ms). 없으면 Long.MIN_VALUE. */
    var pendingDrawSinceMs = Long.MIN_VALUE
        private set
    /** onDraw 가 불릴 때마다(서비스의 초당 그리기 수·감시용). */
    var onDrawn: (() -> Unit)? = null
    /** 이 창이 '보이는' 상태인지(시스템이 창을 숨기면 그리지 않는 게 정상이라 감시에서 뺀다). */
    var windowVisible = true
        private set
    val currentFade: Float get() = fade

    private fun requestDraw() {
        if (pendingDrawSinceMs == Long.MIN_VALUE) pendingDrawSinceMs = android.os.SystemClock.elapsedRealtime()
        postInvalidateOnAnimation()
    }

    /** 1초마다(서비스): 점이 보이는 상태면 한 번 다시 그려, 그리기가 멈췄는지 확인할 수 있게 한다. */
    fun heartbeat() { if (fade > 0f) requestDraw() }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        windowVisible = visibility == VISIBLE
    }

    // ---- 인공 수평선(v0.4.0). 두 띠의 짧은 선을 이은 가상의 선이 지구 수평과 나란하게 ----
    protected val horizonInk = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(40, 40, 40); style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    protected val horizonHalo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    protected var horizonOn = false
        private set
    protected var hRoll = 0f
        private set
    protected var hPitch = 0f
        private set
    private var screenW = 0f
    private var screenX = 0f
    private val loc = IntArray(2)

    /** on=false 또는 자세를 알 수 없으면(평평하게 눕힘 등) 선을 숨긴다. roll·pitchDev 는 HorizonTracker 값(rad). */
    fun setHorizon(on: Boolean, roll: Float, pitchDev: Float) {
        val density = resources.displayMetrics.density
        val changed = on != horizonOn ||
            kotlin.math.abs(roll - hRoll) * (screenW / 2f) >= 0.5f ||
            kotlin.math.abs(pitchDev - hPitch) * pxPerRad() >= 0.5f * density
        if (!changed) return
        horizonOn = on; hRoll = roll; hPitch = pitchDev
        if (fade > 0f) requestDraw()
    }

    /** 피치 1 rad 당 화면 이동(px): 눈과 화면 거리 약 25 cm 로 보고 실제 각도와 맞춘다 [추정]. */
    protected fun pxPerRad(): Float = resources.displayMetrics.ydpi / 0.0254f * 0.25f

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (fixedGeometry) return
        // 화면 회전 때마다(띠 높이가 바뀜) 화면 너비와 이 띠의 위치를 다시 잰다.
        screenW = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).currentWindowMetrics.bounds.width().toFloat()
            } else resources.displayMetrics.widthPixels.toFloat()
        }.getOrNull()?.takeIf { it > 0f } ?: resources.displayMetrics.widthPixels.toFloat()
        screenH = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                (context.getSystemService(Context.WINDOW_SERVICE) as android.view.WindowManager).currentWindowMetrics.bounds.height().toFloat()
            } else resources.displayMetrics.heightPixels.toFloat()
        }.getOrNull()?.takeIf { it > 0f } ?: resources.displayMetrics.heightPixels.toFloat()
        post { getLocationOnScreen(loc); screenX = loc[0].toFloat() }
    }

    /** 화면 너비·이 띠의 화면 x 위치를 직접 정한다(캡처 테스트용 — 실제로는 onSizeChanged 가 잰다). */
    fun setScreenGeometry(widthPx: Float, xPx: Float) { screenW = widthPx; screenX = xPx; fixedGeometry = true; invalidate() }
    private var fixedGeometry = false

    private fun drawHorizon(canvas: Canvas, density: Float, alpha: Int) {
        if (!horizonOn || screenW <= 0f) return
        val h = height.toFloat()
        val cy = (h / 2f - hPitch * pxPerRad()).coerceIn(h * 0.15f, h * 0.85f)
        val x0 = 3f * density; val x1 = width - 3f * density
        val y0 = io.github.manaofacsha.ridedots.motion.Horizon.yAt(screenX + x0, screenW / 2f, cy, hRoll)
        val y1 = io.github.manaofacsha.ridedots.motion.Horizon.yAt(screenX + x1, screenW / 2f, cy, hRoll)
        horizonHalo.strokeWidth = 6f * density; horizonInk.strokeWidth = 3f * density
        horizonHalo.alpha = alpha; horizonInk.alpha = alpha
        canvas.drawLine(x0, y0, x1, y1, horizonHalo)
        canvas.drawLine(x0, y0, x1, y1, horizonInk)
    }

    fun setFade(value: Float) {
        val v = value.coerceIn(0f, 1f)
        if (v != fade) { fade = v; requestDraw() }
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
        pendingDrawSinceMs = Long.MIN_VALUE
        onDrawn?.invoke()
        if (fade <= 0f) return
        drawCues(canvas)
    }

    /** onDraw 본체(진하기 > 0 일 때만). XR 용 [XrCueView] 가 바꿔 그린다. */
    protected open fun drawCues(canvas: Canvas) {
        // 접이식 기기에서 화면이 바뀌면 밀도도 바뀌므로 매번 읽는다.
        val density = resources.displayMetrics.density
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val k = density * scale
        val alpha = (255 * fade).toInt().coerceIn(0, 255)
        val inner = INNER_DP * k
        val outer = OUTER_DP * k
        if (horizontalBand) { drawBand(canvas, w, h, k, alpha); return }
        val spacing = h / dotCount
        val maxShiftY = minOf(spacing * 0.8f, MAX_SHIFT_Y_DP * k)
        drawHorizon(canvas, density, alpha)
        val columns = if (rightSide) floatArrayOf(w - inner, w - outer) else floatArrayOf(inner, outer)
        for ((ci, cx) in columns.withIndex()) {
            // 줄 0 = 가장자리(가까운 층), 줄 1 = 안쪽(먼 층). 균일하면 두 줄이 같다.
            val layer = DepthLayers.layer(ci, depth)
            val r = DepthLayers.sizeDp(dotSizeDp, layer, MAX_DOT_DP) * k / 2f
            val dx = DepthLayers.shiftPx(offX, MAX_SHIFT_X_DP * k, layer)
            val dy = DepthLayers.shiftPx(offY, maxShiftY, layer)
            val a = (alpha * layer.alphaScale).toInt().coerceIn(0, 255)
            fill.alpha = a
            ring.alpha = a
            ring.strokeWidth = maxOf(1f, r * 0.25f)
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

    /**
     * v0.13.0 위·아래 띠(큰 화면): 점 줄이 테두리와 나란히 가로로 놓인다. 좌우 띠와 같은 규칙으로 움직인다 —
     * 좌우 가속 → 점이 줄을 따라 가로로, 앞뒤 가속 → 위아래로(띠 안에서 좌우 띠의 가로 이동과 같은 폭까지).
     */
    private fun drawBand(canvas: Canvas, w: Float, h: Float, k: Float, alpha: Int) {
        val inner = INNER_DP * k
        val outer = OUTER_DP * k
        val n = CueLayout.countAlong(w, screenH, dotCount)
        val spacing = w / n
        val rows = if (edge == CueLayout.Edge.BOTTOM) floatArrayOf(h - inner, h - outer) else floatArrayOf(inner, outer)
        val maxAlong = minOf(spacing * 0.8f, MAX_SHIFT_Y_DP * k)
        for ((ri, cy0) in rows.withIndex()) {
            val layer = DepthLayers.layer(ri, depth)
            val r = DepthLayers.sizeDp(dotSizeDp, layer, MAX_DOT_DP) * k / 2f
            val dx = DepthLayers.shiftPx(offX, maxAlong, layer)
            val dy = DepthLayers.shiftPx(offY, MAX_SHIFT_X_DP * k, layer)
            val a = (alpha * layer.alphaScale).toInt().coerceIn(0, 255)
            fill.alpha = a; ring.alpha = a
            ring.strokeWidth = maxOf(1f, r * 0.25f)
            val stagger = if (ri % 2 == 1) spacing / 2f else 0f
            for (i in -1..n) {
                val cx = (i + 0.5f) * spacing + stagger + dx
                if (cx < cornerSkipPx - r || cx > w - cornerSkipPx + r) continue
                if (cx < -r || cx > w + r) continue
                val cy = cy0 + dy
                canvas.drawCircle(cx, cy, r, fill)
                canvas.drawCircle(cx, cy, r, ring)
            }
        }
    }

    companion object {
        /** 지금 화면에 붙어 있는 점 창 수(진단용, 메인 스레드). 정상은 0(꺼짐) 또는 2(켜짐). 그보다 많으면 옛 창이 남은 것. */
        @Volatile var attachedCount = 0
            private set

        /** 밤·터널 테두리 색(밝기 약 75%, 따뜻한 호박색) [추정] */
        val WARM_RING = Color.rgb(225, 170, 115)
        val WARM_FILL = Color.rgb(20, 16, 12)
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
