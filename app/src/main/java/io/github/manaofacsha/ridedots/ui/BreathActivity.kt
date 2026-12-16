package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.i18n.T

/**
 * 호흡 도우미(v0.4.0): 원이 커질 때 들이쉬고(4초) 작아질 때 내쉰다(6초) — 분당 6회. 소리 없음.
 * 진동 박자(기본 켬): 화면을 계속 보지 않고 눈을 감고 따라 할 수 있게(레드팀: 차 안에서 화면 응시는 멀미에 불리 — Bos 2005).
 * 진동 권한(VIBRATE)은 설치 때 자동 허용되는 일반 권한이다.
 * 탑승 중에는 '실행 중' 알림의 '호흡 도우미' 버튼, 평소에는 도움말 탭에서 연다.
 */
class BreathActivity : Activity() {
    private var startMs = 0L
    private lateinit var circle: BreathCircle
    private lateinit var phaseText: TextView
    private var lastInhale: Boolean? = null
    private var cycles = 0
    private lateinit var vibe: android.widget.Switch

    private fun pulse(pattern: LongArray) = runCatching {
        @Suppress("DEPRECATION")
        val v = if (android.os.Build.VERSION.SDK_INT >= 31) {
            getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else getSystemService(VIBRATOR_SERVICE) as? android.os.Vibrator
        v?.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
    }

    private val frame = object : Runnable {
        override fun run() {
            val el = SystemClock.elapsedRealtime() - startMs
            val p = BreathPacer.at(el)
            circle.size = p.size
            if (p.inhale != lastInhale) {
                if (p.inhale && lastInhale == false) cycles++
                lastInhale = p.inhale
                if (vibe.isChecked) pulse(if (p.inhale) longArrayOf(0, 60) else longArrayOf(0, 60, 120, 60))
            }
            val phase = if (p.inhale) T.r("들이쉬기", "Breathe in") else T.r("내쉬기", "Breathe out")
            phaseText.text = "$phase ${p.secondsLeft}"
            circle.contentDescription = phase
            findViewById<TextView>(R.id.txtBreathCount).text =
                T.r("${cycles}번, ${el / 60000}분 ${(el / 1000) % 60}초", "$cycles breaths, ${el / 60000}m ${(el / 1000) % 60}s")
            circle.postOnAnimation(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_breath)
        EdgeInsets.keepPadding(this) // edge-to-edge(targetSdk 35+)에서 원래 여백 유지
        Adaptive.capActivity(this) // v0.12.0 넓은 화면에서 내용 폭 제한
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        circle = BreathCircle(this)
        findViewById<FrameLayout>(R.id.breathBox).addView(circle, FrameLayout.LayoutParams(-1, -1))
        phaseText = findViewById(R.id.txtBreathPhase)
        findViewById<Button>(R.id.btnBreathDone).setOnClickListener { finish() }
        vibe = findViewById(R.id.swBreathVibe)
        Fold.info(findViewById(R.id.btnBreathInfo), T.r("호흡 도우미", "Breathing guide")) { getString(R.string.breath_detail) }
        handleOnset(intent)
    }

    override fun onNewIntent(intent: android.content.Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOnset(intent)
    }

    /**
     * v0.5.0 '속 불편해요'(알림 버튼)로 열렸을 때: 이번 탑승의 멀미 시작점을 기록하고, 지금 할 일을 맨 위에 보여 준다.
     * 순서의 근거: 눈 감기·앞 보기(Bos 2005, Turner & Griffin 1999) > 느린 호흡(약함~보통) — EFFICACY.md.
     */
    private fun handleOnset(i: android.content.Intent?) {
        val onset = i?.getBooleanExtra(EXTRA_ONSET, false) == true
        val box = findViewById<TextView>(R.id.txtBreathOnset)
        if (!onset) {
            box.visibility = View.GONE
            // v0.8.0 약한 신호: 탑승 중 스스로 호흡 도우미를 열었다(불편했을 수 있음 — 무게는 사람마다 배운다).
            if (i?.getBooleanExtra(EXTRA_FROM_WARNING, false) != true) io.github.manaofacsha.ridedots.service.CueService.noteBreath(this)
            return
        }
        io.github.manaofacsha.ridedots.service.CueService.markOnset(this)
        box.visibility = View.VISIBLE
        box.text = if (io.github.manaofacsha.ridedots.service.CueService.running)
            ONSET_TEXT
        else ONSET_OFF_TEXT
    }

    companion object {
        /** v0.10.0 글 줄이기: ✓ 기록 + 지금 할 일 하나(눈 감기·바깥 보기가 호흡보다 근거가 앞섬) */
        val ONSET_TEXT: String get() = T.r(
            "✓ 기록했어요. 다음엔 미리 알려 드려요\n👀 화면을 끄고 눈을 감거나 바깥을 보세요",
            "✓ Logged. Next time you'll get a heads-up earlier\n👀 Turn off the screen and close your eyes, or look outside",
        )
        val ONSET_OFF_TEXT: String get() = T.r(
            "RideDots가 꺼져 있어서 기록하지 않았어요\n👀 화면을 끄고 눈을 감거나 바깥을 보세요",
            "RideDots is off, so nothing was logged\n👀 Turn off the screen and close your eyes, or look outside",
        )
        const val EXTRA_ONSET = "onset"
        const val EXTRA_FROM_WARNING = "from_warning"
    }

    override fun onResume() {
        super.onResume()
        startMs = SystemClock.elapsedRealtime(); cycles = 0; lastInhale = null
        circle.postOnAnimation(frame)
    }

    override fun onPause() {
        circle.removeCallbacks(frame)
        super.onPause()
    }
}

/** 네오 브루탈리즘 원: 노랑 면 + 두꺼운 검정 테두리 + 오른쪽 아래 그림자. 가장 작을 때 40%, 가장 클 때 100%. */
class BreathCircle(context: Context) : View(context) {
    private val d = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.bd_yellow) }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.bd_ink); style = Paint.Style.STROKE; strokeWidth = 3f * d }
    private val shadow = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.bd_shadow) }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = context.getColor(R.color.bd_ink); style = Paint.Style.STROKE; strokeWidth = 2f * d
        pathEffect = android.graphics.DashPathEffect(floatArrayOf(6f * d, 6f * d), 0f)
    }
    var size = 0f
        set(v) { if (v != field) { field = v; invalidate() } }

    init { importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_YES }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f
        val maxR = minOf(width, height) / 2f - 8f * d
        val r = maxR * (0.4f + 0.6f * size)
        canvas.drawCircle(cx, cy, maxR, guide)
        canvas.drawCircle(cx + 4f * d, cy + 4f * d, r, shadow)
        canvas.drawCircle(cx, cy, r, fill)
        canvas.drawCircle(cx, cy, r, ink)
    }
}
