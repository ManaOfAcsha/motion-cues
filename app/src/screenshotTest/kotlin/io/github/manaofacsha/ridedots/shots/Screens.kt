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

    protected val V = "0.3.1"
    protected fun ctx() = PrefsContext(paparazzi.context)

    protected fun main(state: MainState, tab: Int = 0, setup: (Prefs) -> Unit = {}): View {
        val c = ctx()
        val prefs = Prefs(c)
        setup(prefs)
        val root = LayoutInflater.from(c).inflate(R.layout.activity_main, null)
        val ui = MainUi(root, prefs, onAction = {})
        ui.selectTab(tab, announce = false)
        ui.syncControls()
        ui.render(state, nowMs = 0)
        return root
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

    @Test fun c1_settings() = paparazzi.snapshot(main(MainState(home = off, versionName = V, updateStatus = "최신 버전입니다 (12:30 확인)"), tab = 1))
    @Test fun c2_settings_battery_off() = paparazzi.snapshot(main(MainState(home = off.copy(batteryRestricted = true), versionName = V, samsung = true), tab = 1))

    @Test fun k1_dialog_clear() = paparazzi.snapshot(dialog(MainActivity.DLG_CLEAR))
    @Test fun k2_dialog_research() = paparazzi.snapshot(dialog(MainActivity.DLG_RESEARCH))
    @Test fun k3_dialog_unknown_sources() = paparazzi.snapshot(dialog(MainActivity.DLG_UNKNOWN_SOURCES))
    @Test fun k4_dialog_stop_install() = paparazzi.snapshot(dialog(MainActivity.DLG_STOP_INSTALL))
    @Test fun k5_dialog_tile() = paparazzi.snapshot(dialog(MainActivity.DLG_TILE))
    @Test fun k6_dialog_no_records() = paparazzi.snapshot(dialog(MainActivity.DLG_NO_RECORDS))

    @Test fun d1_research_on() = paparazzi.snapshot(main(MainState(home = off.copy(pendingSurveys = 1, research = true), versionName = V,
        researchCount = 12, cuesShownRides = 6, cuesHiddenRides = 6, surveyedRides = 11), tab = 2) { it.researchEnabled = true })
    @Test fun d2_research_off() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = 2))
    @Test fun e1_info() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = 3))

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

    @Test fun g1_diagnostics() {
        val v = DiagnosticsActivity.buildView(paparazzi.context)
        v.verdict.text = "조용한 상태(정차·등속)라 점이 옅게 쉬는 중입니다. 정상입니다."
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
    @Test fun h2_settings_dark() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = 1))
    @Test fun h3_onboarding_dark() = paparazzi.snapshot(onboarding(Step.OVERLAY, 1, overlayOk = true))
    @Test fun h4_dialog_dark() = paparazzi.snapshot(dialog(MainActivity.DLG_CLEAR))
}

class BigFontShots : Base(DeviceConfig.PIXEL_5.copy(fontScale = 2.0f)) {
    @Test fun i1_home_font200() = paparazzi.snapshot(main(MainState(home = off, versionName = V)))
    @Test fun i2_settings_font200() = paparazzi.snapshot(main(MainState(home = off, versionName = V), tab = 1))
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
