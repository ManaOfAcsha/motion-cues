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

    protected val V = "0.9.0"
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

class PhoneShots : Base(DeviceConfig.PIXEL_5) {
    @Test fun a1_onboarding_intro() = paparazzi.snapshot(onboarding(Step.INTRO, 0))
    @Test fun a2_onboarding_overlay_denied() = paparazzi.snapshot(onboarding(Step.OVERLAY, 1, tried = true))
    @Test fun a3_onboarding_tile_manual() = paparazzi.snapshot(onboarding(Step.TILE, 4, tile = false))
    @Test fun a4_onboarding_notif() = paparazzi.snapshot(onboarding(Step.NOTIF, 2))
    @Test fun a5_onboarding_battery() = paparazzi.snapshot(onboarding(Step.BATTERY, 3, samsung = true))
    @Test fun a6_onboarding_battery_not_yet() = paparazzi.snapshot(onboarding(Step.BATTERY, 3, tried = true))
    @Test fun a7_onboarding_battery_ok() = paparazzi.snapshot(onboarding(Step.BATTERY, 3, batteryOk = true))
    @Test fun a8_onboarding_tile() = paparazzi.snapshot(onboarding(Step.TILE, 4))

    @Test fun b1_home_off() = paparazzi.snapshot(main(MainState(home = off, versionName = V)))
    @Test fun b2_home_running() = paparazzi.snapshot(main(MainState(home = moving, versionName = V)) { it.applyPreset(io.github.manaofacsha.ridedots.settings.Presets.byId("video")!!) })
    @Test fun b3_home_no_permission() = paparazzi.snapshot(main(MainState(home = off.copy(hasOverlay = false), versionName = V)))
    @Test fun b4_home_update_ready() = paparazzi.snapshot(main(MainState(home = off.copy(updateReadyName = "0.3.1"), versionName = V)))
    @Test fun b5_home_sensor_problem() = paparazzi.snapshot(main(MainState(home = moving.copy(sensorStalled = true), versionName = V)))
    @Test fun b7_home_battery_off() = paparazzi.snapshot(main(MainState(home = off.copy(batteryRestricted = true), versionName = V)))
    @Test fun b6_home_survey_custom() = paparazzi.snapshot(main(MainState(home = off.copy(pendingSurveys = 2, research = true), versionName = V)) { it.dotSizeDp = 11 })

    @Test fun c1_settings() = paparazzi.snapshot(main(MainState(home = off, versionName = V, updateStatus = "최신 버전입니다 (12:30 확인)"), tab = MainUi.TAB_SETTINGS))
    @Test fun c3_settings_display() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS) {
        it.applyPreset(io.github.manaofacsha.ridedots.settings.Presets.byId("trainboat")!!)
    }.also { r ->
        // '표시 방식' 카드만 남겨 위로 올린다(움직일 때만 보이기·수평선 스위치 확인용).
        val card = r.findViewById<View>(R.id.swHorizon).parent as View
        val list = card.parent as android.view.ViewGroup
        for (i in 1 until list.childCount) list.getChildAt(i).let { if (it !== card) it.visibility = View.GONE }
    })
    @Test fun c2_settings_battery_off() = paparazzi.snapshot(main(MainState(home = off.copy(batteryRestricted = true), versionName = V, samsung = true), tab = MainUi.TAB_SETTINGS))

    @Test fun k1_dialog_clear() = paparazzi.snapshot(dialog(MainActivity.DLG_CLEAR))
    @Test fun k2_dialog_research() = paparazzi.snapshot(dialog(MainActivity.DLG_RESEARCH))
    @Test fun k3_dialog_unknown_sources() = paparazzi.snapshot(dialog(MainActivity.DLG_UNKNOWN_SOURCES))
    @Test fun k4_dialog_stop_install() = paparazzi.snapshot(dialog(MainActivity.DLG_STOP_INSTALL))
    @Test fun k5_dialog_tile() = paparazzi.snapshot(dialog(MainActivity.DLG_TILE))
    @Test fun k6_dialog_no_records() = paparazzi.snapshot(dialog(MainActivity.DLG_NO_RECORDS))

    @Test fun d1_research_on() = paparazzi.snapshot(main(MainState(home = off.copy(pendingSurveys = 1, research = true), versionName = V,
        researchCount = 12, cuesShownRides = 6, cuesHiddenRides = 6, surveyedRides = 11), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    @Test fun d2_research_off() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_RECORDS))
    private fun effectState(rows: List<Map<String, String>>): MainState {
        val r = io.github.manaofacsha.ridedots.effect.EffectReport.build(rows)
        return MainState(home = off.copy(research = true), versionName = V, researchCount = rows.size,
            cuesShownRides = rows.count { it["condition"] == "cues_on" }, cuesHiddenRides = rows.count { it["condition"] == "cues_off" },
            surveyedRides = rows.size,
            effectHeadline = io.github.manaofacsha.ridedots.effect.EffectReport.headline(r),
            effectDetails = io.github.manaofacsha.ridedots.effect.EffectReport.details(r) { id ->
                io.github.manaofacsha.ridedots.settings.Presets.byId(id)?.label ?: "직접 설정" })
    }
    private var seq = 0
    private fun ride(on: Boolean, misc: Int, preset: String = "default", ride: String = "car_back", day: Int = seq) = mapOf(
        "session_id" to "s${seq++}", "condition" to if (on) "cues_on" else "cues_off", "assignment" to "random_block",
        "duration_s" to "1800", "end_reason" to "user", "preset" to preset, "ride_type" to ride, "misc_max" to misc.toString(),
        "start_local" to "2026-12-%02dT08:00:00+0900".format(1 + day % 28))

    @Test fun d3_effect_early() = paparazzi.snapshot(main(effectState(
        listOf(ride(true, 2), ride(false, 5), ride(false, 4), ride(true, 3), ride(true, 2), ride(false, 6))), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    @Test fun d4_effect_result() {
        val on = listOf(2, 1, 3, 2, 1, 2, 2, 1); val off = listOf(5, 4, 6, 4, 5, 3, 5, 4)
        val rows = on.indices.flatMap { i ->
            listOf(ride(true, on[i], preset = if (i % 2 == 0) "default" else "sensitive", ride = if (i % 3 == 0) "bus" else "car_back"),
                ride(false, off[i], ride = if (i % 3 == 0) "bus" else "car_back"))
        }
        paparazzi.snapshot(main(effectState(rows), tab = MainUi.TAB_RECORDS) { it.researchEnabled = true })
    }
    // v0.5.0 멀미 게이지·나의 멀미 패턴
    private fun patternState(rides: List<io.github.manaofacsha.ridedots.dose.OnsetModel.Ride>, home: io.github.manaofacsha.ridedots.ui.HomeInputs = off): MainState {
        val p = io.github.manaofacsha.ridedots.dose.OnsetModel.profile(rides)
        return MainState(home = home, versionName = V,
            patternHeadline = io.github.manaofacsha.ridedots.dose.OnsetModel.headline(p),
            patternDetails = if (p.ridesUsed == 0) emptyList() else io.github.manaofacsha.ridedots.dose.OnsetModel.details(p),
            patternHasData = rides.isNotEmpty())
    }
    private fun pr(i: Int, dose: Double, onset: Double?, warned: Double? = null) =
        io.github.manaofacsha.ridedots.dose.OnsetModel.Ride("d$i", i.toLong(), 1800.0, dose, onset, onset?.let { 1080.0 + i * 60 }, null, warned)
    private val readyRides = listOf(pr(0, 21.0, 14.2), pr(1, 18.0, 12.8), pr(2, 25.0, 15.5), pr(3, 11.0, null), pr(4, 24.0, 13.9, warned = 700.0), pr(5, 19.0, null, warned = 760.0))
    @Test fun m1_home_gauge() = paparazzi.snapshot(main(MainState(home = moving, versionName = V,
        gaugeLine = "차·버스 · 멀미 게이지 62% · 이대로면 약 7분 뒤 미리 알림")))
    @Test fun m5_home_walking() = paparazzi.snapshot(main(MainState(home = moving, versionName = V,
        gaugeLine = "걷는 중 · 차 밖일 수 있어 멀미 게이지를 멈췄어요")))
    @Test fun m6_home_rail_auto() = paparazzi.snapshot(main(MainState(home = moving, versionName = V,
        gaugeLine = "기차·전철(자동 맞춤) · 멀미 게이지 35%")))
    @Test fun m2_pattern_ready() = paparazzi.snapshot(main(patternState(readyRides), tab = MainUi.TAB_RECORDS))
    @Test fun m3_pattern_learning() = paparazzi.snapshot(main(patternState(listOf(pr(0, 21.0, 14.2), pr(1, 9.0, null))), tab = MainUi.TAB_RECORDS))
    @Test fun m4_breath_onset() {
        val c = paparazzi.context
        val root = LayoutInflater.from(c).inflate(R.layout.activity_breath, null)
        root.findViewById<FrameLayout>(R.id.breathBox).addView(io.github.manaofacsha.ridedots.ui.BreathCircle(c).apply { size = 0.3f },
            FrameLayout.LayoutParams(-1, -1))
        root.findViewById<TextView>(R.id.txtBreathOnset).apply {
            visibility = View.VISIBLE
            text = "기록했어요. 다음부터는 이 지점 전에 미리 알려 드릴게요.\n지금은 화면을 끄고 눈을 감거나, 앞(바깥) 멀리를 보는 게 가장 좋아요. 원을 몇 번 따라 한 뒤 눈을 감고 진동에 맞춰 숨 쉬어 보세요."
        }
        root.findViewById<TextView>(R.id.txtBreathPhase).text = "내쉬기 · 4"
        paparazzi.snapshot(root)
    }

    @Test fun d5_effect_none() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_RECORDS))

    @Test fun e2_breath() {
        val c = paparazzi.context
        val root = LayoutInflater.from(c).inflate(R.layout.activity_breath, null)
        root.findViewById<FrameLayout>(R.id.breathBox).addView(io.github.manaofacsha.ridedots.ui.BreathCircle(c).apply { size = 0.65f },
            FrameLayout.LayoutParams(-1, -1))
        root.findViewById<TextView>(R.id.txtBreathPhase).text = "들이쉬기 · 2"
        root.findViewById<TextView>(R.id.txtBreathCount).text = "3번 · 0분 32초"
        paparazzi.snapshot(root)
    }

    /** 다른 앱 위에 뜬 점 + 수평선(폰이 시계 방향으로 6° 기울어 있고 배가 살짝 들림) */
    @Test fun e3_overlay_horizon() {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        val screen = FrameLayout(c).apply { setBackgroundColor(Color.parseColor("#F2F2F2")) }
        screen.addView(TextView(c).apply {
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
        paparazzi.snapshot(screen)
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
        aiHasData = true)
    private fun now(p: Double, eta: Int?, reason: String?) = io.github.manaofacsha.ridedots.ai.Forecast.Now(p, io.github.manaofacsha.ridedots.ai.Forecast.level(p), eta, reason, false)

    @Test fun n1_home_forecast() = paparazzi.snapshot(main(aiState(moving, io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.31, 9, "흔들림이 평소보다 빨리 쌓여서"), null, ai, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false))))
    @Test fun n2_home_forecast_soon() = paparazzi.snapshot(main(aiState(moving, io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.62, 0, "화면을 오래 보고 있어서"), io.github.manaofacsha.ridedots.ai.Remedy.DEPTH, ai, io.github.manaofacsha.ridedots.context.Ctx.ROAD, false))))
    @Test fun n3_home_forecast_only() = paparazzi.snapshot(main(aiState(moving.copy(hasOverlay = false, systemDots = true), io.github.manaofacsha.ridedots.ui.AiText.forecastCard(true,
        now(0.08, null, null), null, ai, io.github.manaofacsha.ridedots.context.Ctx.RAIL, false))))
    @Test fun n4_home_learned_off() = paparazzi.snapshot(main(aiState(off)))
    @Test fun n5_records_ai() = paparazzi.snapshot(main(aiState(off), tab = MainUi.TAB_RECORDS) { it.tailor = true })
    @Test fun n6_settings_ai() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS) { it.depthDots = true }.also { r ->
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
    @Test fun p1_settings_ask_off() = paparazzi.snapshot(askCard(false))
    @Test fun p2_settings_ask_on() = paparazzi.snapshot(askCard(true))
    // v0.9.0 홈 토글로 끈 직후 '다시 켜기' 줄
    @Test fun p3_home_undo() {
        val c = ctx()
        val root = LayoutInflater.from(c).inflate(R.layout.activity_main, null)
        val ui = MainUi(root, Prefs(c), onAction = {})
        ui.syncControls(); ui.render(withAi(MainState(home = off, versionName = V)), nowMs = 0)
        ui.showUndo(ms = 0)
        paparazzi.snapshot(root)
    }
    @Test fun n7_overlay_depth() = paparazzi.snapshot(overlayShot(depth = true))
    @Test fun n8_dialog_clear_ai() = paparazzi.snapshot(dialog(MainActivity.DLG_CLEAR_AI))

    private fun overlayShot(depth: Boolean): View {
        val c = paparazzi.context
        val d = c.resources.displayMetrics.density
        val screen = FrameLayout(c).apply { setBackgroundColor(Color.parseColor("#F2F2F2")) }
        screen.addView(TextView(c).apply {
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

    @Test fun e1_info() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_HELP))

    @Test fun f1_survey() {
        val root = LayoutInflater.from(paparazzi.context).inflate(R.layout.activity_survey, null)
        root.findViewById<TextView>(R.id.txtWhich).text = "탑승 시작: 2026-12-01 08:12  ·  남은 설문 2건"
        root.findViewById<TextView>(R.id.labelMax).text = "탑승 중 가장 심했을 때: 3 · 위 증상이 조금 있음"
        root.findViewById<SeekBar>(R.id.seekMax).apply { max = 10; progress = 3 }
        root.findViewById<TextView>(R.id.labelEnd).text = "지금: 아직 안 고름 (막대를 움직여 주세요)"
        root.findViewById<SeekBar>(R.id.seekEnd).apply { max = 10; progress = 0 }
        root.findViewById<RadioButton>(R.id.rideBus).isChecked = true
        paparazzi.snapshot(root)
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

    @Test fun s1_study_none() = paparazzi.snapshot(studyCard(io.github.manaofacsha.ridedots.ui.StudyInfo()))
    @Test fun s2_study_active() = paparazzi.snapshot(studyCard(io.github.manaofacsha.ridedots.ui.StudyInfo(
        phase = "ACTIVE", pid = "a1b2c3d4", sentRides = 7, queued = 1, health = true, canProfile = true)))
    @Test fun s3_consent_intro() = paparazzi.snapshot(io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 0, noop))
    @Test fun s4_consent_age() = paparazzi.snapshot(io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 1, noop))
    /** 긴 화면의 아래쪽: 스크롤 안 첫 [skip] 개를 빼고 그린다(Paparazzi 는 긴 이미지를 줄여 버려서) */
    private fun tail(v: View, skip: Int): View {
        val col = (v as ViewGroup).getChildAt(0) as ViewGroup
        repeat(skip) { col.removeViewAt(0) }
        return v
    }
    private fun consentItems() = io.github.manaofacsha.ridedots.ui.ConsentViews.build(paparazzi.context, 3, noop,
        checked = setOf(io.github.manaofacsha.ridedots.research.ConsentText.RIDE, io.github.manaofacsha.ridedots.research.ConsentText.OVERSEAS))
    @Test fun s5_consent_items() = paparazzi.snapshot(consentItems())
    @Test fun s5b_consent_overseas() = paparazzi.snapshot(tail(consentItems(), 4))
    @Test fun s5c_consent_health() = paparazzi.snapshot(tail(consentItems(), 5))
    @Test fun s5d_consent_where() = paparazzi.snapshot(tail(consentItems(), 7))
    @Test fun s6_sent_data() {
        val c = io.github.manaofacsha.ridedots.research.ResearchSchema.Consent(true, true, true, true, true, true, date = "2026-12-01")
        val row = mapOf("session_id" to "x", "start_local" to "2026-12-01T08:12:00+0900", "duration_s" to "1980", "condition" to "cues_on",
            "assignment" to "manual", "preset" to "video", "end_reason" to "user", "mean_horiz_acc_ms2" to "0.42", "p95_horiz_acc_ms2" to "1.1",
            "msdv_lat" to "1.84", "msdv_lon" to "1.02", "phone_pitch_med" to "38", "ride_type" to "car_back", "screen_use" to "video",
            "seat_dir" to "forward", "misc_max" to "4", "misc_end" to "1", "survey_delay_s" to "240")
        val doc = io.github.manaofacsha.ridedots.research.ResearchSchema.rideDoc(row, c, 7, "0.7.0")!!
        val st = io.github.manaofacsha.ridedots.research.ResearchStore.State(
            sent = listOf(io.github.manaofacsha.ridedots.research.ResearchStore.Sent("ride", "participants/{uid}/rides", "2026W49-03", doc, 1796085600000L)))
        paparazzi.snapshot(io.github.manaofacsha.ridedots.ui.SentDataActivity.build(paparazzi.context, st) {})
    }
    @Test fun s7_dialog_withdraw() = paparazzi.snapshot(dialog(MainActivity.DLG_WITHDRAW))
    @Test fun s8_survey_participant() {
        val root = LayoutInflater.from(paparazzi.context).inflate(R.layout.activity_survey, null)
        root.findViewById<TextView>(R.id.txtWhich).text = "탑승 시작: 2026-12-01 08:12"
        root.findViewById<TextView>(R.id.labelMax).text = "탑승 중 가장 심했을 때: 4 · 위 증상이 중간 정도"
        root.findViewById<SeekBar>(R.id.seekMax).apply { max = 10; progress = 4 }
        root.findViewById<TextView>(R.id.labelEnd).text = "지금: 1 · 약간 불편하지만 특별한 증상 없음"
        root.findViewById<SeekBar>(R.id.seekEnd).apply { max = 10; progress = 1 }
        root.findViewById<RadioButton>(R.id.rideCarBack).isChecked = true
        root.findViewById<RadioButton>(R.id.screenGame).isChecked = true
        root.findViewById<View>(R.id.cardSeat).visibility = View.VISIBLE
        root.findViewById<RadioButton>(R.id.seatForward).isChecked = true
        root.findViewById<TextView>(R.id.txtStudyNote).apply {
            visibility = View.VISIBLE
            text = "연구 참여 중: 저장하면 이 답(멀미 점수 포함)과 탑승 요약이 연구 서버로 가요. 건너뛰면 설문 없이 탑승 요약만 가요."
        }
        paparazzi.snapshot(tail(root, 5))
    }

    @Test fun g1_diagnostics() {
        val v = DiagnosticsActivity.buildView(paparazzi.context)
        v.verdict.text = "조용한 상태(정차·등속)라 점이 거의 안 움직입니다. 정상입니다."
        v.testBtn.text = "움직임 확인 (10초 동안 손 움직임 감지 끄기)"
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
        paparazzi.snapshot(v.root)
    }
}

class DarkShots : Base(DeviceConfig.PIXEL_5.copy(nightMode = NightMode.NIGHT)) {
    @Test fun h1_home_running_dark() = paparazzi.snapshot(main(MainState(home = moving.copy(resting = true), versionName = V)))
    @Test fun h2_settings_dark() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS))
    @Test fun h3_onboarding_dark() = paparazzi.snapshot(onboarding(Step.OVERLAY, 1, overlayOk = true))
    @Test fun h4_dialog_dark() = paparazzi.snapshot(dialog(MainActivity.DLG_CLEAR))
}

class BigFontShots : Base(DeviceConfig.PIXEL_5.copy(fontScale = 2.0f)) {
    @Test fun i1_home_font200() = paparazzi.snapshot(main(MainState(home = off, versionName = V)))
    @Test fun i2_settings_font200() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = MainUi.TAB_SETTINGS))
    @Test fun i3_onboarding_font200() = paparazzi.snapshot(onboarding(Step.OVERLAY, 1, tried = true))
    @Test fun i4_dialog_font200() = paparazzi.snapshot(dialog(MainActivity.DLG_UNKNOWN_SOURCES))
    @Test fun i5_onboarding_battery_font200() = paparazzi.snapshot(onboarding(Step.BATTERY, 3, tried = true))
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
        paparazzi.snapshot(col)
    }
}
