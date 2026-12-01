package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.motion.Defaults
import io.github.manaofacsha.ridedots.motion.SensorWatchdog
import io.github.manaofacsha.ridedots.service.CueDiagnostics
import io.github.manaofacsha.ridedots.service.CueService
import java.util.Locale

/**
 * 진단 화면(v0.2.2): 점이 멈춘 것 같을 때 이 화면을 캡처해 보내면 원인을 가를 수 있게 실시간 상태를 보여 준다.
 * 값은 기기 밖으로 보내지 않는다.
 */
class DiagnosticsActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var verdict: TextView
    private lateinit var body: TextView
    private lateinit var testBtn: Button
    private val loop = object : Runnable {
        override fun run() { render(); handler.postDelayed(this, 500) }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val v = buildView(this)
        verdict = v.verdict; body = v.body; testBtn = v.testBtn
        testBtn.setOnClickListener { startMotionTest() }
        v.shareBtn.setOnClickListener { shareLog() }
        v.appInfoBtn.setOnClickListener {
            runCatching {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
        setContentView(v.root)
    }


    override fun onResume() { super.onResume(); handler.post(loop) }
    override fun onPause() { handler.removeCallbacks(loop); super.onPause() }

    private fun startMotionTest() {
        if (!CueService.running) {
            verdict.text = "점이 꺼져 있어요. 홈에서 '시작'을 누른 뒤 다시 와 주세요."
            return
        }
        CueService.motionTestUntilMs = SystemClock.elapsedRealtime() + TEST_MS
        render()
    }

    /** v0.6.2 '진단 기록 공유': 지금 상태 + 최근 30분 기록을 텍스트로(사용자가 고른 앱으로만 보냄). */
    private fun shareLog() {
        render()
        val now = SystemClock.elapsedRealtime()
        val log = CueDiagnostics.log.format(now).ifEmpty { "(기록 없음 — 점을 켠 뒤의 기록만 남습니다)" }
        val text = "RideDots 진단 기록\n${verdict.text}\n\n${body.text}\n\n--- 최근 30분 기록 ---\n$log\n"
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "RideDots 진단 기록 ${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(send, "진단 기록 공유")) }
    }

    private fun f(v: Float, digits: Int = 2) = "%.${digits}f".format(Locale.US, v)
    private fun pct(v: Float) = "%+d%%".format(Locale.US, (v * 100).toInt())

    private fun render() {
        val d = CueDiagnostics
        val now = SystemClock.elapsedRealtime()
        val running = CueService.running
        val testLeft = CueService.motionTestUntilMs - now
        val testing = running && testLeft > 0
        testBtn.text = if (testing) "지금 폰을 좌우로 흔들어 보세요 (${(testLeft + 999) / 1000}초)" else "움직임 확인 (10초 동안 손 움직임 감지 끄기)"
        testBtn.isEnabled = !testing
        val prefs = Prefs(this)
        val windows = DotsOverlayViewCount.attached()
        val age = d.lastFrameAgeMs

        verdict.text = when {
            !running -> "점이 꺼져 있습니다."
            !CueService.currentShowCues -> "연구 비교용 '점 숨김' 탑승이라 점이 보이지 않는 게 정상입니다."
            !d.screenOn -> "화면이 꺼져 있다고 인식했습니다(센서 멈춤 상태)."
            d.stalledNow || age < 0 || age > SensorWatchdog.STALL_MS ->
                "⚠ 센서 신호가 ${if (age < 0) "아직 안 왔습니다" else "${age / 1000}초째 안 옵니다"}. 다시 켜는 중입니다. 이 화면을 캡처해 주세요."
            windows > 2 -> "⚠ 점 창이 ${windows}개 붙어 있습니다(정상 2개). 멈춘 옛 창이 남았을 수 있어요. 캡처해 주세요."
            windows < 2 -> "⚠ 점 창이 ${windows}개뿐입니다(정상 2개). 캡처해 주세요."
            testing -> "움직임 확인 중: 흔들면 가장자리 점이 따라 움직여야 정상입니다."
            !d.active -> "30초 넘게 조용해서 점을 숨겼습니다(움직일 때만 보이기). 정상입니다."
            d.resting -> "조용한 상태(정차·등속)라 점이 거의 안 움직입니다. 정상입니다."
            d.handMoving -> "손으로 폰을 움직이는 중이라 점을 제자리에 잡아 두었습니다(점은 계속 보임). 손을 멈추면 바로 다시 따라갑니다."
            else -> "정상: 센서가 들어오고 점이 움직임을 따라가고 있습니다."
        }
        val lines = listOf(
            "버전 ${BuildConfig.VERSION_NAME} · 안드로이드 ${Build.VERSION.RELEASE} · ${Build.MANUFACTURER} ${Build.MODEL}",
            "상태: ${if (running) "켜짐 (${(now - d.startedAtMs) / 60000}분째)" else "꺼짐"} · 화면 ${if (d.screenOn) "켜짐" else "꺼짐"}",
            "센서 수신/초: 가속 ${f(d.accelPerSec, 0)} · 중력 ${f(d.gravityPerSec, 0)} · 자이로 ${f(d.gyroPerSec, 0)}",
            "마지막 계산: ${if (age < 0) "없음" else "${f(age / 1000f, 1)}초 전"}",
            "센서 종류: ${d.sensorSource.ifEmpty { "-" }} · 등록 ${if (d.registerOk) "정상" else "실패"}",
            "가속 크기: ${f(d.accel)} m/s² (움직임 기준 ${f(Defaults.MOVING_THRESHOLD)})",
            "영점 추정: ${f(d.bias)} m/s²",
            "점 이동: 가로 ${pct(d.offX)} · 세로 ${pct(d.offY)} (최대 ±100%)",
            "손 움직임: ${if (d.handMoving) "감지(점 제자리 유지)" else if (d.handHold) "짧은 회전(잠깐 제자리)" else "없음"} · 회전 ${f(d.gyroRate)} rad/s (기준 ${f(Defaults.HAND_GYRO_RAD_S, 1)} · ${Defaults.HAND_SUSTAIN_MS}ms 연속) · 점은 숨기지 않음",
            "보임: 진하기 ${(d.fade * 100).toInt()}% · ${if (d.resting) "쉼" else if (d.active) "보임" else "숨김"} · 움직일 때만 보이기 ${if (prefs.autoHide) "켬" else "끔"}",
            "점 창: 화면에 ${windows}개 · 서비스 목록 ${d.windowsInList}개 (켜짐일 때 정상 2·2)",
            "센서 멈춤: 감지 ${d.stalls}회 · 재시도 실패 ${d.failures}회 · 회복 ${d.recoveries}회${if (d.altSensorDelay) " · 지금 다른 속도(UI)" else ""}",
            "그리기/초: ${f(d.drawPerSec, 0)} · 화면 켜짐 회복 ${d.wakes}회 · 그리기 멈춤 ${d.drawStalls}회 · 점 창 다시 만듦 ${d.recreates}회",
            "상황 인식: ${d.context} (마지막 10초: ${d.contextWindow}) · 자기장 수신/초 ${f(d.magPerSec, 0)}",
            "상황 특징: ${d.contextFeatures}",
        )
        body.text = lines.joinToString("\n")
        body.visibility = View.VISIBLE
    }

    class Views(val root: View, val verdict: TextView, val testBtn: Button, val body: TextView, val appInfoBtn: Button, val shareBtn: Button)

    companion object {
        private const val TEST_MS = 10_000L

        /** 화면 뼈대(캡처 테스트도 같은 함수를 쓴다). */
        fun buildView(ctx: android.content.Context): Views {
            val dp = ctx.resources.displayMetrics.density
            val pad = (16 * dp).toInt()
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
            col.addView(TextView(ctx).apply {
                text = "진단 — 점이 멈춘 것 같으면 '진단 기록 공유'를 눌러 보내 주세요"
                textSize = 22f; setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD))
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            })
            val shadow = (5 * dp).toInt()
            // 네오 브루탈 카드: 오른쪽·아래 패딩에 그림자 두께 포함
            fun card(v: View, bg: Int) {
                v.setBackgroundResource(bg)
                v.setPadding(pad, pad, pad + shadow, pad + shadow)
                v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = pad }
            }
            val verdict = TextView(ctx).apply {
                textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(ctx.getColor(R.color.bd_on_accent))
                accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            }
            col.addView(verdict); card(verdict, R.drawable.bd_card_yellow)
            val testBtn = Button(ctx, null, 0, R.style.Bd_Button_Lime).apply {
                minHeight = (56 * dp).toInt()
            }
            col.addView(testBtn)
            (testBtn.layoutParams as LinearLayout.LayoutParams).topMargin = pad
            val body = TextView(ctx).apply {
                textSize = 14f; typeface = Typeface.MONOSPACE; setTextIsSelectable(true)
            }
            col.addView(body); card(body, R.drawable.bd_card_surface)
            val shareBtn = Button(ctx, null, 0, R.style.Bd_Button_Lime).apply {
                text = "진단 기록 공유 (최근 30분)"
                minHeight = (56 * dp).toInt()
            }
            col.addView(shareBtn)
            (shareBtn.layoutParams as LinearLayout.LayoutParams).topMargin = pad
            col.addView(TextView(ctx).apply {
                text = "도움말\n• 점이 멈췄다면 바로 위 '진단 기록 공유'를 눌러 보내 주세요. 화면 꺼짐·켜짐 시각과 센서·그리기 횟수가 들어 있어 원인을 가릴 수 있어요(위치·개인 정보 없음).\n• 차가 멈춰 있거나 일정한 속도로 달릴 때는 점이 거의 안 움직이는 게 정상입니다. 점은 그대로 보입니다(쉼).\n" +
                    "• '움직임 확인'을 누르고 폰을 좌우로 흔들었을 때 가장자리 점이 따라 움직이면 센서와 점은 정상입니다.\n" +
                    "• 센서 멈춤이 자주 보이면 아래 버튼으로 앱 정보 > 배터리에서 'RideDots'를 '제한 없음'으로 바꿔 보세요."
                textSize = 14f; setTextColor(ctx.getColor(R.color.bd_ink_muted)); setPadding(0, pad, 0, 0)
            })
            val appInfoBtn = Button(ctx).apply {
                text = "앱 정보(배터리 설정) 열기"
                minHeight = (48 * dp).toInt()
            }
            col.addView(appInfoBtn)
            (appInfoBtn.layoutParams as LinearLayout.LayoutParams).topMargin = pad
            return Views(ScrollView(ctx).apply { addView(col) }, verdict, testBtn, body, appInfoBtn, shareBtn)
        }
    }
}

/** DotsOverlayView 의 붙은 창 수를 읽는 얇은 도우미(테스트에서 바꿔 끼우기 쉽게). */
internal object DotsOverlayViewCount {
    fun attached(): Int = DotsOverlayView.attachedCount
}
