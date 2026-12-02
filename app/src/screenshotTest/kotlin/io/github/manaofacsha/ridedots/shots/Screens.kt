package io.github.manaofacsha.ridedots.shots

import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.LayerDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.TextView
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.NightMode
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.ui.BdDialog
import io.github.manaofacsha.ridedots.ui.DiagnosticsActivity
import io.github.manaofacsha.ridedots.ui.MainActivity
import io.github.manaofacsha.ridedots.ui.HomeInputs
import io.github.manaofacsha.ridedots.ui.MainState
import io.github.manaofacsha.ridedots.ui.MainUi
import io.github.manaofacsha.ridedots.ui.OnboardingContent
import io.github.manaofacsha.ridedots.ui.OnboardingContent.Step
import org.junit.Rule
import org.junit.Test

/**
 * docs/screenshots 용 실제 렌더링 캡처(Paparazzi, 에뮬레이터 없이 layoutlib).
 * 실행: ANDROID_HOME=... ./gradlew -Pscreenshots -Pandroid.useAndroidX=true :app:recordPaparazziDebug
 */
abstract class Base(config: DeviceConfig) {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = config, theme = "AppTheme", maxPercentDifference = 0.0)
    @get:Rule val testName = org.junit.rules.TestName()

    /** 캡처 + 보이는 글자 수 기록(CharCount) */
    protected fun snap(v: View) {
        paparazzi.snapshot(v)
        val name = "${javaClass.simpleName}.${testName.methodName}"
        CharCount.record(name, v)
        audit(name, v)
    }

    /** 자동 대비 감사(ContrastAudit): 기준 미달이 하나라도 있으면 실패 → 회귀 방지 */
    protected open val forceDarkSim = false
    protected fun audit(name: String, v: View) {
        val w = paparazzi.context.resources.displayMetrics.widthPixels
        val issues = ContrastAudit.audit(name, v, w, simulateForceDark = forceDarkSim)
        if (issues.isNotEmpty()) throw AssertionError("대비 기준 미달 ${issues.size}곳:\n" + issues.joinToString("\n"))
        // '너무 튄다' 회귀 방지: 강조색 원색(노랑·분홍·하늘·라임)은 주 행동·지금 상태에만 → 화면 면적 40% 넘으면 실패(v0.11.0 최대 약 33%, 글자 200% 홈)
        val share = ContrastAudit.lastAccentShare
        if (share > 0.40) throw AssertionError("강조색 원색 면적 %.0f%% > 40%% — 넓은 면은 옅은 톤(bd_*_soft)으로".format(share * 100))
    }

    protected val V = "0.10.0"
    protected fun ctx() = PrefsContext(paparazzi.context)

    protected fun main(state: MainState, tab: Int = 0, setup: (Prefs) -> Unit = {}): View {
        val c = ctx()
        val prefs = Prefs(c)
        setup(prefs)
        val root = LayoutInflater.from(c).inflate(R.layout.activity_main, null)
        val ui = MainUi(root, prefs, onAction = {})
        ui.selectTab(tab, announce = false)
        ui.syncControls()
        ui.render(withAi(state), nowMs = 0)
        return root
    }

    protected val emptyAi = io.github.manaofacsha.ridedots.ai.Ai.compute(emptyList())
    /** v0.8.0 예보·맞춤 카드가 비어 보이지 않게 '기록 없음' 상태 글을 채운다(직접 준 값이 있으면 그대로). */
    protected fun withAi(s: MainState): MainState {
        val f = if (s.forecast == io.github.manaofacsha.ridedots.ui.ForecastCard())
            io.github.manaofacsha.ridedots.ui.AiText.forecastCard(s.home.running, null, null, emptyAi, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false) else s.forecast
        return s.copy(forecast = f,
            modelHeadline = s.modelHeadline.ifEmpty { io.github.manaofacsha.ridedots.ui.AiText.modelHeadline(emptyAi) },
            tailorHeadline = s.tailorHeadline.ifEmpty { io.github.manaofacsha.ridedots.ai.Bandit.headline(emptyAi.bandit, null) })
    }

    protected fun onboarding(step: Step, index: Int, n: Int = 5, overlayOk: Boolean = false, tried: Boolean = false, tile: Boolean? = null,
                             batteryOk: Boolean = false, samsung: Boolean = false): View {
        val root = LayoutInflater.from(paparazzi.context).inflate(R.layout.activity_onboarding, null)
        val c = OnboardingContent.of(step, overlayOk = overlayOk, notifOk = false, batteryOk = batteryOk, tried = tried,
            notifPermanentlyDenied = false, tileResult = tile, sdk = 34, samsung = samsung)
        OnboardingContent.render(root, c, index, n)
        return root
    }

    /** 확인 창: 실제 창처럼 어두운 바탕 가운데에 카드 */
    protected fun dialog(spec: BdDialog.Spec): View {
        val c = paparazzi.context
        val v = BdDialog.buildView(c, spec)
        return FrameLayout(c).apply {
            setBackgroundColor(Color.parseColor("#77746C"))
            addView(v.root, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.CENTER))
        }
    }

    protected val off = HomeInputs(hasOverlay = true, running = false)
    protected val moving = HomeInputs(hasOverlay = true, running = true, active = true)
}

class PhoneShots : PhoneShotsBase(DeviceConfig.PIXEL_5)
abstract class PhoneShotsBase(config: DeviceConfig) : Base(config) {
    @Test fun a1_onboarding_intro() = snap(onboarding(Step.INTRO, 0))
    @Test fun a2_onboarding_overlay_denied() = snap(onboarding(Step.OVERLAY, 1, tried = true))
    @Test fun a3_onboarding_tile_manual() = snap(onboarding(Step.TILE, 4, tile = false))
    @Test fun a4_onboarding_notif() = snap(onboarding(Step.NOTIF, 2))
    @Test fun a5_onboarding_battery() = snap(onboarding(Step.BATTERY, 3, samsung = true))
    @Test fun a6_onboarding_battery_not_yet() = snap(onboarding(Step.BATTERY, 3, tried = true))
    @Test fun a7_onboarding_battery_ok() = snap(onboarding(Step.BATTERY, 3, batteryOk = true))
    @Test fun a8_onboarding_tile() = snap(onboarding(Step.TILE, 4))

    @Test fun b1_home_off() = snap(main(MainState(home = off, versionName = V)))
    @Test fun b2_home_running() = snap(main(MainState(home = moving, versionName = V)) { it.applyPreset(io.github.manaofacsha.ridedots.settings.Presets.byId("video")!!) })
    @Test fun b3_home_no_permission() = snap(main(MainState(home = off.copy(hasOverlay = false), versionName = V)))
    @Test fun b4_home_update_ready() = snap(main(MainState(home = off.copy(updateReadyName = "0.3.1"), versionName = V)))
    @Test fun b5_home_sensor_problem() = snap(main(MainState(home = moving.copy(sensorStalled = true), versionName = V)))
    @Test fun b7_home_battery_off() = snap(main(MainState(home = off.copy(batteryRestricted = true), versionName = V)))
    @Test fun b6_home_survey_custom() = snap(main(MainState(home = off.copy(pendingSurveys = 2, research = true), versionName = V)) { it.dotSizeDp = 11 })

    @Test fun c1_settings() = snap(main(MainState(home = off, versionName = V, updateStatus = "최신 · 0.10.0"), tab = MainUi.TAB_SETTINGS))
    @Test fun c3_settings_display() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS) {
        it.applyPreset(io.github.manaofacsha.ridedots.settings.Presets.byId("trainboat")!!)
    }.also { r ->
        // '표시 방식' 카드만 남겨 위로 올린다(움직일 때만 보이기·수평선 스위치 확인용).
        val card = r.findViewById<View>(R.id.swHorizon).parent as View
        val list = card.parent as android.view.ViewGroup
        for (i in 1 until list.childCount) list.getChildAt(i).let { if (it !== card) it.visibility = View.GONE }
    })
    @Test fun c2_settings_battery_off() = snap(main(MainState(home = off.copy(batteryRestricted = true), versionName = V, samsung = true), tab = MainUi.TAB_SETTINGS))

    @Test fun k1_dialog_clear() = snap(dialog(MainActivity.DLG_CLEAR))
    @Test fun k2_dialog_research() = snap(dialog(MainActivity.DLG_RESEARCH))
    @Test fun k3_dialog_unknown_sources() = snap(dialog(MainActivity.DLG_UNKNOWN_SOURCES))
    @Test fun k4_dialog_stop_install() = snap(dialog(MainActivity.DLG_STOP_INSTALL))
    @Test fun k5_dialog_tile() = snap(dialog(MainActivity.DLG_TILE))
    @Test fun k6_dialog_no_records() = snap(dialog(MainActivity.DLG_NO_RECORDS))

    @Test fun d1_research_on() = snap(main(MainState(home = off.copy(pendingSurveys = 1, research = true), versionName = V,
        researchCount = 12, cuesShownRides = 6, cuesHiddenRides = 6, surveyedRides = 11), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    @Test fun d2_research_off() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_RECORDS))
    private fun effectState(rows: List<Map<String, String>>): MainState {
        val r = io.github.manaofacsha.ridedots.effect.EffectReport.build(rows)
        return MainState(home = off.copy(research = true), versionName = V, researchCount = rows.size,
            cuesShownRides = rows.count { it["condition"] == "cues_on" }, cuesHiddenRides = rows.count { it["condition"] == "cues_off" },
            surveyedRides = rows.size,
            effectHeadline = io.github.manaofacsha.ridedots.effect.EffectReport.headline(r), effect = r,
            effectDetails = io.github.manaofacsha.ridedots.effect.EffectReport.details(r) { id ->
                io.github.manaofacsha.ridedots.settings.Presets.byId(id)?.label ?: "직접 설정" })
    }
    private var seq = 0
    private fun ride(on: Boolean, misc: Int, preset: String = "default", ride: String = "car_back", day: Int = seq) = mapOf(
        "session_id" to "s${seq++}", "condition" to if (on) "cues_on" else "cues_off", "assignment" to "random_block",
        "duration_s" to "1800", "end_reason" to "user", "preset" to preset, "ride_type" to ride, "misc_max" to misc.toString(),
        "start_local" to "2026-12-%02dT08:00:00+0900".format(1 + day % 28))

    @Test fun d3_effect_early() = snap(main(effectState(
        listOf(ride(true, 2), ride(false, 5), ride(false, 4), ride(true, 3), ride(true, 2), ride(false, 6))), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    @Test fun d4_effect_result() {
        val on = listOf(2, 1, 3, 2, 1, 2, 2, 1); val off = listOf(5, 4, 6, 4, 5, 3, 5, 4)
        val rows = on.indices.flatMap { i ->
            listOf(ride(true, on[i], preset = if (i % 2 == 0) "default" else "sensitive", ride = if (i % 3 == 0) "bus" else "car_back"),
                ride(false, off[i], ride = if (i % 3 == 0) "bus" else "car_back"))
        }
        snap(main(effectState(rows), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    }
    // v0.5.0 멀미 게이지·나의 멀미 패턴
    private fun patternState(rides: List<io.github.manaofacsha.ridedots.dose.OnsetModel.Ride>, home: io.github.manaofacsha.ridedots.ui.HomeInputs = off): MainState {
        val p = io.github.manaofacsha.ridedots.dose.OnsetModel.profile(rides)
        return MainState(home = home, versionName = V,
            patternHeadline = io.github.manaofacsha.ridedots.dose.OnsetModel.headline(p),
            patternDetails = if (p.ridesUsed == 0) emptyList() else io.github.manaofacsha.ridedots.dose.OnsetModel.details(p),
            patternHasData = rides.isNotEmpty(), pattern = p)
    }
    private fun pr(i: Int, dose: Double, onset: Double?, warned: Double? = null) =
        io.github.manaofacsha.ridedots.dose.OnsetModel.Ride("d$i", i.toLong(), 1800.0, dose, onset, onset?.let { 1080.0 + i * 60 }, null, warned)
    private val readyRides = listOf(pr(0, 21.0, 14.2), pr(1, 18.0, 12.8), pr(2, 25.0, 15.5), pr(3, 11.0, null), pr(4, 24.0, 13.9, warned = 700.0), pr(5, 19.0, null, warned = 760.0))
    @Test fun m1_home_gauge() = snap(main(MainState(home = moving, versionName = V,
        gaugeLine = "차·버스 · 멀미 게이지 62% · 이대로면 약 7분 뒤 미리 알림")))
    @Test fun m5_home_walking() = snap(main(MainState(home = moving, versionName = V,
        gaugeLine = "걷는 중 · 게이지 멈춤")))
    @Test fun m6_home_rail_auto() = snap(main(MainState(home = moving, versionName = V,
        gaugeLine = "기차·전철(자동 맞춤) · 멀미 게이지 35%")))
    @Test fun m2_pattern_ready() = snap(main(patternState(readyRides), tab = MainUi.TAB_RECORDS))
    @Test fun m3_pattern_learning() = snap(main(patternState(listOf(pr(0, 21.0, 14.2), pr(1, 9.0, null))), tab = MainUi.TAB_RECORDS))
    @Test fun m4_breath_onset() {
        val c = paparazzi.context
        val root = LayoutInflater.from(c).inflate(R.layout.activity_breath, null)
        root.findViewById<FrameLayout>(R.id.breathBox).addView(io.github.manaofacsha.ridedots.ui.BreathCircle(c).apply { size = 0.3f },
            FrameLayout.LayoutParams(-1, -1))
        root.findViewById<TextView>(R.id.txtBreathOnset).apply {
            visibility = View.VISIBLE
            text = io.github.manaofacsha.ridedots.ui.BreathActivity.ONSET_TEXT
        }
        root.findViewById<TextView>(R.id.txtBreathPhase).text = "내쉬기 · 4"
        snap(root)
    }

    @Test fun d5_effect_none() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_RECORDS))

    @Test fun e2_breath() {
        val c = paparazzi.context
        val root = LayoutInflater.from(c).inflate(R.layout.activity_breath, null)
        root.findViewById<FrameLayout>(R.id.breathBox).addView(io.github.manaofacsha.ridedots.ui.BreathCircle(c).apply { size = 0.65f },
            FrameLayout.LayoutParams(-1, -1))
        root.findViewById<TextView>(R.id.txtBreathPhase).text = "들이쉬기 · 2"
        root.findViewById<TextView>(R.id.txtBreathCount).text = "3번 · 0분 32초"
        snap(root)
    }

    /** 다른 앱 위에 뜬 점 + 수평선(폰이 시계 방향으로 6° 기울어 있고 배가 살짝 들림) */
    @Test fun e3_overlay_horizon() {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        val screen = FrameLayout(c).apply { setBackgroundColor(Color.parseColor("#F2F2F2")) }
        screen.addView(TextView(c).apply {
            tag = ContrastAudit.SKIP_TAG // 다른 앱 흉내(앱 디자인 아님)
            text = "다른 앱 화면(예: 글 읽기)\n\n" + "가장자리 점은 차의 움직임을, 양옆의 짧은 선은 진짜 수평을 보여 줘요. ".repeat(12)
            textSize = 16f; setTextColor(Color.parseColor("#333333")); setPadding((80 * d).toInt(), (40 * d).toInt(), (80 * d).toInt(), 0)
        }, FrameLayout.LayoutParams(-1, -1))
        val w = (io.github.manaofacsha.ridedots.ui.DotsOverlayView.STRIP_WIDTH_DP * d).toInt()
        val screenW = 1080f
        for (right in listOf(false, true)) {
            val v = io.github.manaofacsha.ridedots.ui.DotsOverlayView(c, right)
            v.setScreenGeometry(screenW, if (right) screenW - w else 0f)
            v.setOffset(-0.4f, 0.2f)
            v.setHorizon(true, 6f * Math.PI.toFloat() / 180f, -0.02f)
            screen.addView(v, FrameLayout.LayoutParams(w, -1, if (right) android.view.Gravity.END else android.view.Gravity.START))
            v.alpha = 0.7f
        }
        snap(screen)
    }

    // ---------------- v0.8.0 나만의 멀미 예보 · 맞춤 ----------------
    /** 합성 기록: 탑승 14번(불편 4번·한 번 누르기 5번), 맞춤 찾기로 균일/깊이/수평선/이른 알림을 섞어 씀 */
    private val aiRides = run {
        val rnd = kotlin.random.Random(8)
        (0 until 14).map { i ->
            val arm = io.github.manaofacsha.ridedots.ai.Remedy.entries[i % 4]
            var e = 0.0
            val mins = (1..30).map { m -> e += 2.0 * (0.7 + rnd.nextDouble() * 0.6); io.github.manaofacsha.ridedots.ai.Forecast.Minute(m, kotlin.math.sqrt(e), kotlin.math.sqrt(10.0), 0.2, 0.8) }
            val onset = if (i % 4 == 0 || i == 5) 14.5 + i % 3 else null
            io.github.manaofacsha.ridedots.ai.RideRecord("s$i", i * 1000L, 8, 30, onset, if (i % 3 == 0) (if (onset != null) 2 else 0) else null,
                if (i == 7) listOf(io.github.manaofacsha.ridedots.ai.SignalEvent(io.github.manaofacsha.ridedots.ai.Signal.SCREEN_AWAY, 18)) else emptyList(),
                arm.id, true, mins.takeWhile { onset == null || it.minute < onset + 1 })
        }
    }
    private val ai = io.github.manaofacsha.ridedots.ai.Ai.compute(aiRides)
    private fun aiState(home: HomeInputs, fc: io.github.manaofacsha.ridedots.ui.ForecastCard? = null) = MainState(home = home, versionName = V,
        forecast = fc ?: io.github.manaofacsha.ridedots.ui.AiText.forecastCard(home.running, null, null, ai, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false),
        modelHeadline = io.github.manaofacsha.ridedots.ui.AiText.modelHeadline(ai), modelDetails = io.github.manaofacsha.ridedots.ui.AiText.modelDetails(ai),
        tailorHeadline = io.github.manaofacsha.ridedots.ai.Bandit.headline(ai.bandit, null), tailorDetails = io.github.manaofacsha.ridedots.ai.Bandit.details(ai.bandit),
        aiHasData = true, ai = ai)
    private fun now(p: Double, eta: Int?, reason: String?) = io.github.manaofacsha.ridedots.ai.Forecast.Now(p, io.github.manaofacsha.ridedots.ai.Forecast.level(p), eta, reason, false)

    @Test fun n1_home_forecast() = snap(main(aiState(moving, io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.31, 9, "흔들림이 평소보다 빨리 쌓여서"), null, ai, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false))))
    @Test fun n2_home_forecast_soon() = snap(main(aiState(moving, io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.62, 0, "화면을 오래 보고 있어서"), io.github.manaofacsha.ridedots.ai.Remedy.DEPTH, ai, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false))))
    @Test fun n3_home_forecast_only() = snap(main(aiState(moving.copy(hasOverlay = false, systemDots = true), io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.08, null, null), null, ai, io.github.manaofacsha.ridedots.context.Ctx.RAIL, false))))
    @Test fun n4_home_learned_off() = snap(main(aiState(off)))
    @Test fun n5_records_ai() = snap(main(aiState(off), tab = MainUi.TAB_RECORDS) { it.tailor = true })
    @Test fun n6_settings_ai() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS) { it.depthDots = true }.also { r ->
        val card = r.findViewById<View>(R.id.swDepth).parent as View
        val list = card.parent as android.view.ViewGroup
        for (i in 1 until list.childCount) list.getChildAt(i).let { if (it !== card) it.visibility = View.GONE }
    })
    // v0.9.0 설정 > 탑승 후 질문(선택): 꺼짐(기본) / 켬
    private fun askCard(on: Boolean) = main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS) { it.askAfterRide = on }.also { r ->
        val card = r.findViewById<View>(R.id.cardAsk)
        val list = card.parent as android.view.ViewGroup
        for (i in 1 until list.childCount) list.getChildAt(i).let { if (it !== card) it.visibility = View.GONE }
    }
    @Test fun p1_settings_ask_off() = snap(askCard(false))
    @Test fun p2_settings_ask_on() = snap(askCard(true))
    // v0.9.0 홈 토글로 끈 직후 '다시 켜기' 줄
    @Test fun p3_home_undo() {
        val c = ctx()
        val root = LayoutInflater.from(c).inflate(R.layout.activity_main, null)
        val ui = MainUi(root, Prefs(c), onAction = {})
        ui.syncControls(); ui.render(withAi(MainState(home = off, versionName = V)), nowMs = 0)
        ui.showUndo(ms = 0)
        snap(root)
    }
    @Test fun n7_overlay_depth() = snap(overlayShot(depth = true))
    @Test fun n8_dialog_clear_ai() = snap(dialog(MainActivity.DLG_CLEAR_AI))

    private fun overlayShot(depth: Boolean): View {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        val screen = FrameLayout(c).apply { setBackgroundColor(Color.parseColor("#F2F2F2")) }
        screen.addView(TextView(c).apply {
            tag = ContrastAudit.SKIP_TAG // 다른 앱 흉내(앱 디자인 아님)
            text = "다른 앱 화면(예: 글 읽기)\n\n" + "깊이 점: 가장자리 줄은 크고 많이, 안쪽 줄은 작고 옅고 적게 움직여요. ".repeat(12)
            textSize = 16f; setTextColor(Color.parseColor("#333333")); setPadding((80 * d).toInt(), (40 * d).toInt(), (80 * d).toInt(), 0)
        }, FrameLayout.LayoutParams(-1, -1))
        val w = (io.github.manaofacsha.ridedots.ui.DotsOverlayView.STRIP_WIDTH_DP * d).toInt()
        for (right in listOf(false, true)) {
            val v = io.github.manaofacsha.ridedots.ui.DotsOverlayView(c, right)
            v.setScreenGeometry(1080f, if (right) 1080f - w else 0f)
            v.dotSizeDp = 10
            v.depth = depth
            v.setOffset(-0.35f, 0.5f)
            screen.addView(v, FrameLayout.LayoutParams(w, -1, if (right) android.view.Gravity.END else android.view.Gravity.START))
            v.alpha = 0.7f
        }
        return screen
    }

    @Test fun e1_info() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_HELP))

    @Test fun f1_survey() {
        val root = LayoutInflater.from(paparazzi.context).inflate(R.layout.activity_survey, null)
        root.findViewById<TextView>(R.id.txtWhich).text = "탑승 시작: 2026-12-01 08:12 · 남은 2건"
        root.findViewById<TextView>(R.id.labelMax).text = "가장 심할 때: 3 · 위 증상이 조금 있음"
        root.findViewById<SeekBar>(R.id.seekMax).apply { max = 10; progress = 3 }
        root.findViewById<TextView>(R.id.labelEnd).text = "지금: 막대를 움직여요"
        root.findViewById<SeekBar>(R.id.seekEnd).apply { max = 10; progress = 0 }
        root.findViewById<RadioButton>(R.id.rideBus).isChecked = true
        snap(root)
    }

    // ---------- v0.7.0 연구 참여 ----------
    private fun studyCard(st: io.github.manaofacsha.ridedots.ui.StudyInfo): View {
        val root = main(MainState(home = off, versionName = "0.7.0", study = st), tab = MainUi.TAB_RECORDS)
        val card = root.findViewById<View>(R.id.cardStudy)
        (card.parent as ViewGroup).removeView(card)
        return FrameLayout(paparazzi.context).apply {
            setBackgroundResource(R.color.bd_bg); setPadding(32, 0, 32, 32)
            addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }
    private val noop = object : io.github.manaofacsha.ridedots.ui.ConsentViews.Actions {
        override fun next() {}; override fun later() {}; override fun privacy() {}; override fun refuse(msg: String) {}
        override fun join(c: io.github.manaofacsha.ridedots.research.ResearchSchema.Consent) {}; override fun profile() {}
    }

    @Test fun s1_study_none() = snap(studyCard(io.github.manaofacsha.ridedots.ui.StudyInfo()))
    @Test fun s2_study_active() = snap(studyCard(io.github.manaofacsha.ridedots.ui.StudyInfo(
        phase = "ACTIVE", pid = "a1b2c3d4", sentRides = 7, queued = 1, health = true, canProfile = true)))
    @Test fun s3_consent_intro() = snap(io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 0, noop))
    @Test fun s4_consent_age() = snap(io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 1, noop))
    /** 긴 화면의 아래쪽: 스크롤 안 첫 [skip] 개를 빼고 그린다(Paparazzi 는 긴 이미지를 줄여 버려서) */
    private fun tail(v: View, skip: Int): View {
        val col = (v as ViewGroup).getChildAt(0) as ViewGroup
        repeat(skip) { col.removeViewAt(0) }
        return v
    }
    private fun consentItems() = io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 3, noop,
        checked = setOf(io.github.manaofacsha.ridedots.research.ConsentText.RIDE, io.github.manaofacsha.ridedots.research.ConsentText.OVERSEAS))
    @Test fun s5_consent_items() = snap(consentItems())
    @Test fun s5b_consent_overseas() = snap(tail(consentItems(), 4))
    @Test fun s5c_consent_health() = snap(tail(consentItems(), 5))
    @Test fun s5d_consent_where() = snap(tail(consentItems(), 7))
    /** v0.11.2 '멀미 점수 보내기'를 고른 상태(노랑 칩) — s5c 는 안 고른 상태(빈 칩). 다크·200%·강제 다크 흉내에서도 돈다 */
    @Test fun s5e_consent_health_checked() = snap(tail(io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 3, noop,
        checked = setOf(io.github.manaofacsha.ridedots.research.ConsentText.RIDE, io.github.manaofacsha.ridedots.research.ConsentText.OVERSEAS,
            io.github.manaofacsha.ridedots.research.ConsentText.HEALTH)), 5))
    @Test fun s6_sent_data() {
        val c = io.github.manaofacsha.ridedots.research.ResearchSchema.Consent(true, true, true, true, true, true, date = "2026-12-01")
        val row = mapOf("session_id" to "x", "start_local" to "2026-12-01T08:12:00+0900", "duration_s" to "1980", "condition" to "cues_on",
            "assignment" to "manual", "preset" to "video", "end_reason" to "user", "mean_horiz_acc_ms2" to "0.42", "p95_horiz_acc_ms2" to "1.1",
            "msdv_lat" to "1.84", "msdv_lon" to "1.02", "phone_pitch_med" to "38", "ride_type" to "car_back", "screen_use" to "video",
            "seat_dir" to "forward", "misc_max" to "4", "misc_end" to "1", "survey_delay_s" to "240")
        val doc = io.github.manaofacsha.ridedots.research.ResearchSchema.rideDoc(row, c, 7, "0.7.0")!!
        val st = io.github.manaofacsha.ridedots.research.ResearchStore.State(
            sent = listOf(io.github.manaofacsha.ridedots.research.ResearchStore.Sent("ride", "participants/{uid}/rides", "2026W49-03", doc, 1796085600000L)))
        snap(io.github.manaofacsha.ridedots.ui.SentDataActivity.build(paparazzi.context, st) {})
    }
    @Test fun s7_dialog_withdraw() = snap(dialog(MainActivity.DLG_WITHDRAW))
    @Test fun s8_survey_participant() {
        val root = LayoutInflater.from(paparazzi.context).inflate(R.layout.activity_survey, null)
        root.findViewById<TextView>(R.id.txtWhich).text = "탑승 시작: 2026-12-01 08:12"
        root.findViewById<TextView>(R.id.labelMax).text = "가장 심할 때: 4 · 위 증상이 중간 정도"
        root.findViewById<SeekBar>(R.id.seekMax).apply { max = 10; progress = 4 }
        root.findViewById<TextView>(R.id.labelEnd).text = "지금: 1 · 약간 불편하지만 특별한 증상 없음"
        root.findViewById<SeekBar>(R.id.seekEnd).apply { max = 10; progress = 1 }
        root.findViewById<RadioButton>(R.id.rideCarBack).isChecked = true
        root.findViewById<RadioButton>(R.id.screenGame).isChecked = true
        root.findViewById<View>(R.id.cardSeat).visibility = View.VISIBLE
        root.findViewById<RadioButton>(R.id.seatForward).isChecked = true
        root.findViewById<TextView>(R.id.txtStudyNote).apply {
            visibility = View.VISIBLE
            text = "연구 참여 중 · 저장하면 답(멀미 점수 포함)도 서버로 가요"
        }
        snap(tail(root, 5))
    }

    @Test fun g1_diagnostics() {
        val v = DiagnosticsActivity.buildView(paparazzi.context)
        v.verdict.text = "✓ 정차·등속이라 거의 안 움직여요 · 정상"
        v.testBtn.text = "움직임 확인"
        v.body.text = listOf(
            "버전 0.3.0 · 안드로이드 14 · Google Pixel 5",
            "상태: 켜짐 (12분째) · 화면 켜짐",
            "센서 수신/초: 가속 50 · 중력 50 · 자이로 50",
            "마지막 계산: 0.0초 전",
            "센서 종류: linear_acceleration · 등록 정상",
            "점 이동: 가로 +3% · 세로 -1% (최대 ±100%)",
            "점 창: 화면에 2개 · 서비스 목록 2개",
            "센서 멈춤: 감지 0회 · 재시도 실패 0회 · 회복 0회",
        ).joinToString("\n")
        snap(v.root)
    }
}

class DarkShots : Base(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT)) {
    @Test fun h1_home_running_dark() = snap(main(MainState(home = moving.copy(resting = true), versionName = V)))
    @Test fun h2_settings_dark() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS))
    @Test fun h3_onboarding_dark() = snap(onboarding(Step.OVERLAY, 1, overlayOk = true))
    @Test fun h4_dialog_dark() = snap(dialog(MainActivity.DLG_CLEAR))
}

class BigFontShots : Base(DeviceConfig.PIXEL_5.copy(fontScale = 2.0f)) {
    @Test fun i1_home_font200() = snap(main(MainState(home = off, versionName = V)))
    @Test fun i2_settings_font200() = snap(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS))
    @Test fun i3_onboarding_font200() = snap(onboarding(Step.OVERLAY, 1, tried = true))
    @Test fun i4_dialog_font200() = snap(dialog(MainActivity.DLG_UNKNOWN_SOURCES))
    @Test fun i5_onboarding_battery_font200() = snap(onboarding(Step.BATTERY, 3, tried = true))
}

/** 아이콘 시트: 앱 아이콘(큰/48px/테마 아이콘), 알림·타일 아이콘(24dp 를 밝은/어두운 바탕에) */
class IconShots : Base(DeviceConfig.PIXEL_5.copy(screenHeight = 1500, screenWidth = 1080)) {
    private fun adaptive(sizePx: Int, mono: Boolean = false): View {
        val c = paparazzi.context
        val bg = if (mono) ColorDrawable(Color.parseColor("#DCE4F5")) else c.getDrawable(R.drawable.ic_launcher_background)!!
        val fg = c.getDrawable(if (mono) R.drawable.ic_launcher_monochrome else R.drawable.ic_launcher_foreground)!!.mutate()
        if (mono) fg.setTint(Color.parseColor("#2B3A67"))
        val layer = LayerDrawable(arrayOf(bg, fg))
        // 적응형 아이콘: 108dp 캔버스 중 가운데 72dp 가 보임 → 1/6 씩 잘라 냄
        val inset = -sizePx / 4
        layer.setLayerInset(0, inset, inset, inset, inset); layer.setLayerInset(1, inset, inset, inset, inset)
        return View(c).apply {
            background = layer
            layoutParams = LinearLayout.LayoutParams(sizePx, sizePx).apply { setMargins(24, 24, 24, 24) }
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, o: Outline) { o.setOval(0, 0, view.width, view.height) }
            }
            clipToOutline = true
        }
    }

    private fun small(res: Int, px: Int, bgColor: String, tint: String): View = FrameLayout(paparazzi.context).apply {
        setBackgroundColor(Color.parseColor(bgColor))
        layoutParams = LinearLayout.LayoutParams(px * 2, px * 2).apply { setMargins(24, 24, 24, 24) }
        addView(ImageView(context).apply {
            setImageDrawable(context.getDrawable(res)!!.mutate().apply { setTint(Color.parseColor(tint)) })
            layoutParams = FrameLayout.LayoutParams(px, px).apply { leftMargin = px / 2; topMargin = px / 2 }
        })
    }

    @Test fun j1_icons() {
        val c = paparazzi.context
        val col = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#FFF6E5")); setPadding(24, 24, 24, 24) }
        fun row(vararg vs: View) = LinearLayout(c).apply { gravity = android.view.Gravity.CENTER_VERTICAL; vs.forEach { addView(it) } }
        fun label(t: String) = TextView(c).apply { text = t; textSize = 14f; setTextColor(Color.BLACK); setPadding(24, 8, 0, 0) }
        col.addView(label("앱 아이콘 (원형 마스크, 300·160·96·48px) / 아래: 안드로이드 13 테마 아이콘"))
        col.addView(row(adaptive(300), adaptive(160), adaptive(96), adaptive(48)))
        col.addView(row(adaptive(160, mono = true), adaptive(96, mono = true), adaptive(48, mono = true)))
        col.addView(label("알림 상태바 아이콘 · 빠른 설정 타일 아이콘 (24dp=63px, 밝은/어두운 바탕)"))
        col.addView(row(
            small(R.drawable.ic_stat_dots, 63, "#202124", "#FFFFFF"), small(R.drawable.ic_stat_dots, 63, "#FFFFFF", "#202124"),
            small(R.drawable.ic_stat_dots, 32, "#202124", "#FFFFFF"),
        ))
        col.addView(row(
            small(R.drawable.ic_tile, 63, "#3C4043", "#FFFFFF"), small(R.drawable.ic_tile, 63, "#D3E3FD", "#041E49"),
            small(R.drawable.ic_tile, 32, "#D3E3FD", "#041E49"),
        ))
        col.addView(label("탭·상태 아이콘"))
        col.addView(row(*listOf(R.drawable.ic_tab_home, R.drawable.ic_tab_settings, R.drawable.ic_tab_research, R.drawable.ic_tab_info, R.drawable.ic_bell)
            .map { small(it, 56, "#FFD23F", "#111111") }.toTypedArray()))
        col.addView(row(*listOf(R.drawable.ic_st_lock, R.drawable.ic_st_off, R.drawable.ic_st_warn, R.drawable.ic_st_hidden, R.drawable.ic_st_rest, R.drawable.ic_st_moving)
            .map { small(it, 56, "#FFD23F", "#111111") }.toTypedArray()))
        snap(col)
    }
}

// ---------------- v0.11.0 대비 감사: 모든 화면을 다크·글자 200%·강제 다크 흉내로도 ----------------
/** 다크 모드에서 PhoneShots 전부(캡처 + 대비 감사) */
class DarkAllShots : PhoneShotsBase(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
/** 글자 200% 에서 PhoneShots 전부 */
class BigFontAllShots : PhoneShotsBase(DeviceConfig.PIXEL_5.copy(fontScale = 2.0f))
/**
 * 강제 다크(삼성·샤오미 등 '앱에도 다크 모드 적용') 흉내. 실제 앱은 테마에서 forceDarkAllowed=false 로 막지만(ThemeGuardShots),
 * 막는 줄이 빠져도 글자가 사라지지 않는지 이중으로 본다(밝은 테마 화면의 배경·글자 색을 HWUI 규칙대로 뒤집어 계산).
 */
class ForceDarkSimShots : PhoneShotsBase(DeviceConfig.PIXEL_5) { override val forceDarkSim = true }

/** 눌림·비활성·선택 상태 견본(모든 버튼·칩·체크·탭·스위치·꼬리표) */
class StateShots : StateShotsBase(DeviceConfig.PIXEL_5.copy(screenHeight = 4200))
abstract class StateShotsBase(config: DeviceConfig) : Base(config) {
    private fun sheet(): View {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        val col = LinearLayout(c).apply {
            orientation = LinearLayout.VERTICAL; setBackgroundResource(R.color.bd_bg); setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (16 * d).toInt())
        }
        fun row(vararg vs: View) = io.github.manaofacsha.ridedots.ui.widget.FlowLayout(c).apply { vs.forEach { addView(it) } }.also { col.addView(it) }
        fun lp(v: View) = v.apply { layoutParams = ViewGroup.MarginLayoutParams(-2, -2).apply { setMargins(0, (6 * d).toInt(), (8 * d).toInt(), 0) } }
        fun label(t: String) = col.addView(TextView(c, null, 0, R.style.Bd_Text_Muted).apply { text = t; setPadding(0, (10 * d).toInt(), 0, 0) })
        fun states(make: (String) -> View) = row(
            lp(make("보통")), lp(make("눌림").apply { isPressed = true }), lp(make("꺼짐").apply { isEnabled = false }))
        val buttons = listOf(R.style.Bd_Button to "흰", R.style.Bd_Button_Yellow to "노랑", R.style.Bd_Button_Pink to "분홍",
            R.style.Bd_Button_Lime to "라임", R.style.Bd_Button_Link to "링크", R.style.Bd_TextButton to "글자")
        for ((st, nm) in buttons) { label("버튼 · $nm"); states { s -> android.widget.Button(c, null, 0, st).apply { text = s } } }
        label("버튼 · 하늘(홈 쉼 토글)")
        states { s -> android.widget.Button(c, null, 0, R.style.Bd_Button).apply { setBackgroundResource(R.drawable.bd_btn_sky); setTextColor(c.getColorStateList(R.color.bd_text_enabled)); text = s } }
        label("칩")
        row(lp(RadioButton(c, null, 0, R.style.Bd_Chip).apply { text = "안 고름" }), lp(RadioButton(c, null, 0, R.style.Bd_Chip).apply { text = "고름"; isChecked = true }),
            lp(RadioButton(c, null, 0, R.style.Bd_Chip).apply { text = "눌림"; isPressed = true }), lp(RadioButton(c, null, 0, R.style.Bd_Chip).apply { text = "꺼짐"; isEnabled = false }),
            lp(RadioButton(c, null, 0, R.style.Bd_Chip).apply { text = "고름·꺼짐"; isChecked = true; isEnabled = false }))
        label("체크(동의 항목)")
        row(lp(android.widget.CheckBox(c, null, 0, R.style.Bd_Check).apply { text = "안 고름" }), lp(android.widget.CheckBox(c, null, 0, R.style.Bd_Check).apply { text = "고름"; isChecked = true }),
            lp(android.widget.CheckBox(c, null, 0, R.style.Bd_Check).apply { text = "꺼짐"; isEnabled = false }))
        label("하단 탭")
        col.addView(LinearLayout(c).apply {
            listOf("홈" to R.drawable.ic_tab_home, "설정" to R.drawable.ic_tab_settings, "기록" to R.drawable.ic_tab_research, "도움말" to R.drawable.ic_tab_info).forEachIndexed { i, (t, ic) ->
                addView(TextView(c, null, 0, R.style.Bd_Tab).apply {
                    text = t; setCompoundDrawablesRelativeWithIntrinsicBounds(0, ic, 0, 0); compoundDrawableTintList = compoundDrawableTintList /* 앱처럼 XML drawableTop 과 같게: 스타일 색조 다시 적용 */; isSelected = i == 0; isPressed = i == 2
                    layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
                })
            }
        })
        label("스위치")
        for ((t, on, en) in listOf(Triple("켜짐", true, true), Triple("꺼짐", false, true), Triple("꺼짐·못 바꿈", false, false), Triple("켜짐·못 바꿈", true, false)))
            col.addView(android.widget.Switch(c, null, 0, R.style.Bd_Switch).apply { text = t; isChecked = on; isEnabled = en })
        label("꼬리표 · 슬라이더")
        row(lp(TextView(c, null, 0, R.style.Bd_Tag).apply { text = "v0.11.0" }))
        col.addView(SeekBar(c, null, 0, R.style.Seek).apply { max = 10; progress = 4; layoutParams = LinearLayout.LayoutParams(-1, (56 * d).toInt()) })
        col.addView(SeekBar(c, null, 0, R.style.Seek).apply { max = 10; progress = 4; isEnabled = false; layoutParams = LinearLayout.LayoutParams(-1, (56 * d).toInt()) })
        label("확인 창 버튼(시스템 버튼 줄 스타일)")
        states { s -> android.widget.Button(c, null, 0, R.style.Bd_DialogButton).apply { text = s } }
        return col
    }
    @Test fun t1_states() = snap(sheet())
}
class StateDarkShots : StateShotsBase(DeviceConfig.PIXEL_5.copy(screenHeight = 4200, nightMode = NightMode.NIGHT))
class StateFontShots : StateShotsBase(DeviceConfig.PIXEL_5.copy(screenHeight = 6000, fontScale = 2.0f))

/** 실제 폰 경로 막기: 모든 화면 테마가 강제 다크를 끄고, 위젯 기본 스타일이 우리 것으로 정해져 있는지 */
class ThemeGuardShots : Base(DeviceConfig.PIXEL_5) {
    @Test fun forceDarkBlocked() {
        val c = paparazzi.context
        for (theme in listOf(R.style.AppTheme, R.style.Bd_Dialog, R.style.Bd_DialogWindow)) {
            val a = c.resources.newTheme().apply { applyStyle(theme, true) }.obtainStyledAttributes(intArrayOf(android.R.attr.forceDarkAllowed))
            val allowed = a.getBoolean(0, true); a.recycle()
            org.junit.Assert.assertFalse("테마 $theme 가 강제 다크를 허용함", allowed)
        }
    }
}


// ---------------- v0.11.2 회귀 방지: 동의 화면 '멀미 점수 보내기' × 밝은/다크 × 체크/미체크 ----------------
/**
 * 회장 제보(2026-12-02, v0.10.0) "멀미 점수 보내기 선택 화면이 미선택일 때 텍스트가 아예 안 보인다".
 * 원인: 분홍 카드 안 TextView 를 전부 검정(bd_on_accent)으로 칠했는데 체크 칩(CheckBox)도 TextView 라 같이 검정 →
 * 다크 모드 빈 칩(#1E1E1E) 위 검정 글자 1.1:1. v0.11.0 에서 고쳤지만 감사 캡처는 '미체크'만 있어 체크 쪽은 우연히만 덮였다.
 * 여기서는 네 조합을 이름으로 못 박고, ① 체크 칩 글자를 감사가 **실제로 쟀는지** ② 기준 통과인지 ③ 칩 글자색이
 * 상태별 selector(체크/미체크 색이 다름)로 남아 있는지(누가 고정색으로 덮어쓰지 않았는지)를 직접 확인한다.
 */
abstract class ConsentHealthMatrix(config: DeviceConfig) : Base(config) {
    private val noop = object : io.github.manaofacsha.ridedots.ui.ConsentViews.Actions {
        override fun next() {}; override fun later() {}; override fun privacy() {}; override fun refuse(msg: String) {}
        override fun join(c: io.github.manaofacsha.ridedots.research.ResearchSchema.Consent) {}; override fun profile() {}
    }
    private fun healthCard(checked: Boolean): View {
        val T = io.github.manaofacsha.ridedots.research.ConsentText
        val v = io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 3, noop,
            checked = setOf(T.RIDE, T.OVERSEAS) + (if (checked) setOf(T.HEALTH) else emptySet()))
        val col = (v as ViewGroup).getChildAt(0) as ViewGroup
        repeat(5) { col.removeViewAt(0) }   // 맨 위가 '멀미 점수 보내기' 카드
        return v
    }
    private fun run(checked: Boolean) {
        val v = healthCard(checked)
        v.jumpDrawablesToCurrentState()  // 체크 동그라미 상태 애니메이션을 끝 상태로(캡처가 매번 같게)
        snap(v)  // 캡처 + 전체 대비 감사(미달이면 여기서 실패)
        val box = ContrastAudit.lastTexts.firstOrNull { it.view is android.widget.CheckBox && it.view.text.contains("건강 관련 정보 제공") }
            ?: throw AssertionError("'멀미 점수 보내기'(건강) 체크 칩 글자를 대비 감사가 재지 못했다(가려졌거나 빠짐)")
        val cb = box.view as android.widget.CheckBox
        check(cb.isChecked == checked) { "체크 상태가 기대와 다름" }
        if (box.ratio < box.need) throw AssertionError("체크 칩 글자 대비 %.2f:1 < %.1f (checked=%s)".format(box.ratio, box.need, checked))
        // setTextColor(int) 로 덮으면 상태 없는 단색 목록이 된다(밝은 모드는 체크/미체크 글자색이 둘 다 #111 이라 색 비교로는 못 잡음)
        if (!cb.textColors.isStateful) throw AssertionError("체크 칩 글자색이 상태와 무관한 고정색 #%06X — 칩 면은 상태마다 바뀌므로 selector(bd_chip_text)를 유지해야 함".format(cb.currentTextColor and 0xFFFFFF))
    }
    @Test fun health_unchecked() = run(false)
    @Test fun health_checked() = run(true)
}
class ConsentHealthLight : ConsentHealthMatrix(DeviceConfig.PIXEL_5)
class ConsentHealthDark : ConsentHealthMatrix(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT))
