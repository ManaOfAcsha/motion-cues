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
import io.github.manaofacsha.ridedots.i18n.T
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
        EdgeInsets.keepPadding(this) // edge-to-edge(targetSdk 35+)에서 원래 여백 유지
        Adaptive.capActivity(this) // v0.12.0 넓은 화면에서 내용 폭 제한
    }


    override fun onResume() { super.onResume(); handler.post(loop) }
    override fun onPause() { handler.removeCallbacks(loop); super.onPause() }

    private fun startMotionTest() {
        if (!CueService.running) {
            verdict.text = T.r("꺼져 있어요. 홈에서 먼저 '시작'을 누르세요", "RideDots is off. Tap Start on the home screen first")
            return
        }
        CueService.motionTestUntilMs = SystemClock.elapsedRealtime() + TEST_MS
        render()
    }

    /** v0.6.2 '진단 기록 공유': 지금 상태 + 최근 30분 기록을 텍스트로(사용자가 고른 앱으로만 보냄). */
    private fun shareLog() {
        render()
        val now = SystemClock.elapsedRealtime()
        val log = CueDiagnostics.log.format(now).ifEmpty { T.r("(기록 없음: 점을 켠 뒤의 기록만 남아요)", "(No log yet: only events after the dots are turned on are kept)") }
        val text = T.r("RideDots 진단 기록", "RideDots diagnostics log") + "\n${verdict.text}\n\n${body.text}\n\n" +
            T.r("--- 최근 30분 기록 ---", "--- Last 30 minutes ---") + "\n$log\n\n" +
            io.github.manaofacsha.ridedots.service.CrashKeeper.report(this) + "\n" // v0.15.0 꺼진 이유·오류·마지막 저장 기록
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, T.r("RideDots 진단 기록", "RideDots diagnostics log") + " ${BuildConfig.VERSION_NAME}")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        runCatching { startActivity(Intent.createChooser(send, T.r("진단 기록 공유", "Share diagnostics log"))) }
    }

    private fun f(v: Float, digits: Int = 2) = "%.${digits}f".format(Locale.US, v)
    private fun pct(v: Float) = "%+d%%".format(Locale.US, (v * 100).toInt())

    private fun render() {
        val d = CueDiagnostics
        val now = SystemClock.elapsedRealtime()
        val running = CueService.running
        // v0.13.1: '확인 안 함'은 Long.MIN_VALUE 라 그대로 빼면 넘쳐서 큰 양수 → '확인 중(9223372036854…초)'으로 보였다(v0.2.2부터).
        val until = CueService.motionTestUntilMs
        val testLeft = if (until == Long.MIN_VALUE) 0L else until - now
        val testing = running && testLeft > 0
        testBtn.text = if (testing) T.r("폰을 좌우로 흔드세요(${(testLeft + 999) / 1000}초)", "Shake the phone side to side (${(testLeft + 999) / 1000}s)") else T.r("움직임 확인", "Motion test")
        testBtn.isEnabled = !testing
        val prefs = Prefs(this)
        val windows = DotsOverlayViewCount.attached()
        val age = d.lastFrameAgeMs

        verdict.text = when {
            // v0.10.0 글 줄이기: 판정은 한 줄(✓ 정상 / ⚠ 문제). 숫자는 아래 '자세히 ▸'.
            !running -> T.r("꺼져 있어요", "Off")
            !CueService.currentShowCues -> T.r("✓ '예보만 쓰기' 중이에요. 점은 폰 기본 기능이 보여 줘요", "✓ Forecast only. Your phone's built-in feature shows the dots")
            !d.screenOn -> T.r("화면이 꺼진 것으로 보고 센서를 쉬고 있어요", "Screen looks off, sensors are resting")
            d.stalledNow || age < 0 || age > SensorWatchdog.STALL_MS ->
                if (age < 0) T.r("⚠ 센서 신호가 아직 없어요. 다시 켜는 중이니 기록을 보내 주세요", "⚠ No sensor signal yet. Restarting, please send the log")
                else T.r("⚠ 센서 신호가 ${age / 1000}초째 없어요. 다시 켜는 중이니 기록을 보내 주세요", "⚠ No sensor signal for ${age / 1000}s. Restarting, please send the log")
            // v0.13.0: 큰 화면은 위·아래 띠까지 4개가 정상(CueLayout)
            windows != (CueService.cueLayoutNow?.edges?.size ?: 2) ->
                T.r("⚠ 점 창이 ${windows}개예요(정상은 ${CueService.cueLayoutNow?.edges?.size ?: 2}개). 기록을 보내 주세요",
                    "⚠ $windows dot windows (expected ${CueService.cueLayoutNow?.edges?.size ?: 2}). Please send the log")
            testing -> T.r("흔들었을 때 점이 따라오면 정상이에요", "If the dots follow when you shake, all good")
            !d.active -> T.r("✓ 정상: 흔들림이 없어서 숨겼어요(30초)", "✓ OK: hidden while still (30s)")
            d.resting -> T.r("✓ 정상: 멈춰 있거나 일정한 속도라 점이 거의 안 움직여요", "✓ OK: stopped or at steady speed, so the dots barely move")
            d.handMoving -> T.r("✓ 손으로 움직이는 중이라 점을 잠깐 고정했어요", "✓ Moving by hand, dots held in place for now")
            else -> T.r("✓ 정상: 점이 움직임을 따라가요", "✓ OK: dots follow the motion")
        }
        val on = T.r("켜짐", "on"); val off = T.r("꺼짐", "off")
        val layout = io.github.manaofacsha.ridedots.service.CueService.cueLayoutNow?.let { p -> p.edges.joinToString("") { it.tag } + " ×" + p.scale } ?: "-"
        val lines = listOf(
            T.r("버전 ${BuildConfig.VERSION_NAME}, 안드로이드 ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}",
                "Version ${BuildConfig.VERSION_NAME}, Android ${Build.VERSION.RELEASE}, ${Build.MANUFACTURER} ${Build.MODEL}"),
            T.r("상태: ${if (running) "켜짐(${(now - d.startedAtMs) / 60000}분째)" else "꺼짐"}, 화면 ${if (d.screenOn) on else off}",
                "Status: ${if (running) "on (${(now - d.startedAtMs) / 60000} min)" else "off"}, screen ${if (d.screenOn) on else off}"),
            T.r("센서 수신/초: 가속 ${f(d.accelPerSec, 0)}, 중력 ${f(d.gravityPerSec, 0)}, 자이로 ${f(d.gyroPerSec, 0)}",
                "Sensor events/s: accel ${f(d.accelPerSec, 0)}, gravity ${f(d.gravityPerSec, 0)}, gyro ${f(d.gyroPerSec, 0)}"),
            T.r("마지막 계산: ${if (age < 0) "없음" else "${f(age / 1000f, 1)}초 전"}",
                "Last update: ${if (age < 0) "none" else "${f(age / 1000f, 1)}s ago"}"),
            T.r("센서 종류: ${d.sensorSource.ifEmpty { "-" }}, 등록 ${if (d.registerOk) "정상" else "실패"}",
                "Sensors: ${d.sensorSource.ifEmpty { "-" }}, registration ${if (d.registerOk) "OK" else "failed"}"),
            T.r("가속 크기: ${f(d.accel)} m/s²(움직임 기준 ${f(Defaults.MOVING_THRESHOLD)})",
                "Acceleration: ${f(d.accel)} m/s² (motion threshold ${f(Defaults.MOVING_THRESHOLD)})"),
            T.r("영점 추정: ${f(d.bias)} m/s²", "Estimated bias: ${f(d.bias)} m/s²"),
            T.r("점 이동: 가로 ${pct(d.offX)}, 세로 ${pct(d.offY)}(최대 ±100%)",
                "Dot offset: horizontal ${pct(d.offX)}, vertical ${pct(d.offY)} (max ±100%)"),
            T.r("손 움직임: ${if (d.handMoving) "감지(점 제자리 유지)" else if (d.handHold) "짧은 회전(잠깐 제자리)" else "없음"}, " +
                    "회전 ${f(d.gyroRate)} rad/s(기준 ${f(Defaults.HAND_GYRO_RAD_S, 1)}, ${Defaults.HAND_SUSTAIN_MS}ms 연속), 점은 숨기지 않음",
                "Hand motion: ${if (d.handMoving) "detected (dots held)" else if (d.handHold) "brief turn (held briefly)" else "none"}, " +
                    "rotation ${f(d.gyroRate)} rad/s (threshold ${f(Defaults.HAND_GYRO_RAD_S, 1)} for ${Defaults.HAND_SUSTAIN_MS} ms), dots stay visible"),
            T.r("보임: 진하기 ${(d.fade * 100).toInt()}%, ${if (d.resting) "쉼" else if (d.active) "보임" else "숨김"}, 움직일 때만 보이기 ${if (prefs.autoHide) "켬" else "끔"}",
                "Visibility: opacity ${(d.fade * 100).toInt()}%, ${if (d.resting) "resting" else if (d.active) "shown" else "hidden"}, show only when moving ${if (prefs.autoHide) "on" else "off"}"),
            T.r("밤·터널에 맞추기: ${if (d.visibility < 0f) "꺼짐" else "어두움 ${(d.visibility * 100).toInt()}%"}",
                "Night & tunnel: ${if (d.visibility < 0f) "off" else "dark ${(d.visibility * 100).toInt()}%"}"),
            T.r("점 창: 화면에 ${windows}개, 서비스 목록 ${d.windowsInList}개(켜져 있을 때 두 숫자가 같으면 정상), 배치 $layout",
                "Dot windows: $windows on screen, ${d.windowsInList} in service list (should match while on), layout $layout"),
            T.r("센서 멈춤: 감지 ${d.stalls}회, 재시도 실패 ${d.failures}회, 회복 ${d.recoveries}회${if (d.altSensorDelay) ", 지금 다른 속도(UI)" else ""}",
                "Sensor stalls: ${d.stalls} detected, ${d.failures} retries failed, ${d.recoveries} recovered${if (d.altSensorDelay) ", now at alternate rate (UI)" else ""}"),
            T.r("그리기/초: ${f(d.drawPerSec, 0)}, 화면 켜짐 회복 ${d.wakes}회, 그리기 멈춤 ${d.drawStalls}회, 점 창 다시 만듦 ${d.recreates}회",
                "Draws/s: ${f(d.drawPerSec, 0)}, wake recoveries ${d.wakes}, draw stalls ${d.drawStalls}, windows rebuilt ${d.recreates}"),
            T.r("상황 인식: ${d.context}(마지막 10초: ${d.contextWindow}), 자기장 수신/초 ${f(d.magPerSec, 0)}",
                "Context: ${d.context} (last 10s: ${d.contextWindow}), magnetometer events/s ${f(d.magPerSec, 0)}"),
            T.r("상황 특징: ${d.contextFeatures}", "Context features: ${d.contextFeatures}"),
        )
        body.text = lines.joinToString("\n")
    }

    class Views(val root: View, val verdict: TextView, val testBtn: Button, val body: TextView, val appInfoBtn: Button, val shareBtn: Button)

    companion object {
        private const val TEST_MS = 10_000L
        val HELP: String get() = T.r(
            "• 점이 멈췄다면 '기록 보내기'를 눌러 보내 주세요. 화면이 꺼지고 켜진 시각과 센서, 그리기 횟수가 들어 있어서 원인을 찾을 수 있어요(위치나 개인 정보는 없어요).\n" +
                "• 차가 멈춰 있거나 일정한 속도로 달릴 때는 점이 거의 안 움직이는 게 정상이에요. 점은 그대로 보여요(쉼).\n" +
                "• '움직임 확인'을 누르면 10초 동안 손 움직임 감지를 꺼요. 이때 폰을 좌우로 흔들어서 가장자리 점이 따라 움직이면 센서와 점은 정상이에요.\n" +
                "• 센서 멈춤이 자주 보이면 '배터리 설정' > 배터리에서 'RideDots'를 '제한 없음'으로 바꿔 보세요.",
            "• If the dots stopped, tap Send log. It includes when the screen turned off and on, plus sensor and drawing counts, so the cause can be found (no location or personal info).\n" +
                "• When the car is stopped or moving at a steady speed, the dots barely move. That's normal, and they stay visible (resting).\n" +
                "• Tap Motion test to turn off hand-motion detection for 10 seconds, then shake the phone side to side. If the edge dots follow, the sensors and dots are working.\n" +
                "• If sensor stalls show up often, open Battery settings > Battery and set RideDots to Unrestricted.",
        )

        /** 화면 뼈대(캡처 테스트도 같은 함수를 쓴다). */
        fun buildView(ctx: android.content.Context): Views {
            val dp = ctx.resources.displayMetrics.density
            val pad = (16 * dp).toInt()
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(pad, pad, pad, pad) }
            val head = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = android.view.Gravity.CENTER_VERTICAL }
            col.addView(head)
            head.addView(TextView(ctx).apply {
                text = T.r("진단", "Diagnostics")
                textSize = 26f; setTypeface(Typeface.create("sans-serif-black", Typeface.BOLD))
                if (Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            // v0.10.0: 긴 안내는 ⓘ 창으로
            val info = Button(ctx, null, 0, R.style.Bd_TextButton).apply { text = "ⓘ" }
            head.addView(info, LinearLayout.LayoutParams((48 * dp).toInt(), (48 * dp).toInt()))
            Fold.info(info, T.r("진단", "Diagnostics")) { HELP }
            // 정적 카드(그림자 없음, v0.9.0): 누를 수 있는 버튼과 헷갈리지 않게
            fun card(v: View, bg: Int) {
                v.setBackgroundResource(bg)
                v.setPadding(pad, pad, pad, pad)
                v.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { topMargin = pad }
            }
            val verdict = TextView(ctx).apply {
                textSize = 17f; setTypeface(typeface, Typeface.BOLD); setTextColor(ctx.getColor(R.color.bd_ink))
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
            val shareBtn = Button(ctx, null, 0, R.style.Bd_Button_Lime).apply {
                text = T.r("기록 보내기", "Send log")
                contentDescription = T.r("진단 기록 공유, 최근 30분", "Share diagnostics log, last 30 minutes")
                minHeight = (56 * dp).toInt()
            }
            col.addView(shareBtn)
            (shareBtn.layoutParams as LinearLayout.LayoutParams).topMargin = pad
            // 측정값(숫자 목록)은 접어 둔다 — 공유 기록에는 늘 들어간다
            val more = Button(ctx, null, 0, R.style.Bd_TextButton).apply { contentDescription = T.r("측정값 자세히", "Measurement details") }
            col.addView(more, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = pad / 2 })
            col.addView(body); card(body, R.drawable.bd_card_surface)
            Fold.bind(more, body)
            val appInfoBtn = Button(ctx).apply {
                text = T.r("배터리 설정", "Battery settings")
                contentDescription = T.r("앱 정보, 배터리 설정 열기", "Open app info for battery settings")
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
