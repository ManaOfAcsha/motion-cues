package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.content.Context
import android.os.Build
import android.view.View
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.CompoundButton
import android.widget.ImageView
import android.widget.RadioButton
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.settings.Presets
import io.github.manaofacsha.ridedots.ui.widget.FlowLayout

/** 화면이 그릴 값 전부. 서비스·업데이트에서 값을 모으는 일은 MainActivity 가 하고, 여기서는 그리기만 한다(캡처 테스트가 같은 코드를 쓴다). */
data class MainState(
    val home: HomeInputs,
    val fallback: Boolean = false,
    val versionName: String,
    val researchCount: Int = 0,
    val cuesShownRides: Int = 0,
    val cuesHiddenRides: Int = 0,
    val surveyedRides: Int = 0,
    val autoUpdate: Boolean = true,
    val wifiOnly: Boolean = true,
    val updateStatus: String = "",
    val updateChanges: List<String> = emptyList(),
    val canInstall: Boolean = true,
    val installing: Boolean = false,
    /** 삼성(One UI) → 절전 예외 안내·버튼 추가 */
    val samsung: Boolean = false,
    /** '나에게 효과가 있나' 한 문장·자세히(v0.4.0) */
    val effectHeadline: String = "",
    val effectDetails: List<String> = emptyList(),
    val effectGood: Boolean = false,
    /** v0.5.0 탑승 중 멀미 게이지 한 줄(꺼져 있으면 null) */
    val gaugeLine: String? = null,
    /** v0.5.0 '나의 멀미 패턴' */
    val patternHeadline: String = "",
    val patternDetails: List<String> = emptyList(),
    val patternHasData: Boolean = false,
    /** v0.7.0 연구 참여 카드 */
    val study: StudyInfo = StudyInfo(),
    /** v0.8.0 홈 멀미 예보 카드 */
    val forecast: ForecastCard = ForecastCard(),
    /** v0.8.0 내 기록: 예보 모델·맞춤 찾기 */
    val modelHeadline: String = "",
    val modelDetails: List<String> = emptyList(),
    val tailorHeadline: String = "",
    val tailorDetails: List<String> = emptyList(),
    val aiHasData: Boolean = false,
    /** v0.10.0 그림(막대)용 원자료. 없으면 막대 없이 글 한 줄만 */
    val ai: io.github.manaofacsha.ridedots.ai.Ai.Snapshot? = null,
    val tailorPaused: String? = null,
    val pattern: io.github.manaofacsha.ridedots.dose.OnsetModel.Profile? = null,
    val effect: io.github.manaofacsha.ridedots.effect.EffectReport.Report? = null,
)

/**
 * 홈 '멀미 예보' 카드. level: -1 꺼짐·재는 중 · 0 맑음 · 1 주의 · 2 곧 불편.
 * v0.10.0: 화면엔 신호등(level) + [big]/[bigSub] + [badge] 만. [body] 는 ⓘ 창(자세한 설명·고지).
 */
data class ForecastCard(
    val title: String = T.r("멀미 예보", "Sickness forecast"),
    val body: String = "",
    val level: Int = -1,
    /** 타는 중이면 '불편해요'·'탈것 고치기' 버튼을 보인다 */
    val riding: Boolean = false,
    val onsetMarked: Boolean = false,
    /** 큰 글자 한 덩어리("9분", "앞을 보세요", "괜찮아요")와 옆 보조 한 줄 */
    val big: String = "",
    val bigSub: String = "",
    /** 짧은 배지("추정"/"배우는 중"). 한계 표시는 지우지 않고 여기로. */
    val badge: String? = null,
    /** 주의·곧 불편일 때 이유 한 줄 */
    val reason: String? = null,
    /** 꺼져 있을 때 학습 진행 막대('불편해요' n / total). total 0 이면 안 보임 */
    val learnDone: Int = 0,
    val learnTotal: Int = 0,
    val vehicle: String? = null,
)

/** 연구 참여 카드에 보일 값(research/ResearchStore 상태에서 MainActivity 가 만든다). */
data class StudyInfo(
    /** NONE | ACTIVE | WITHDRAWING */
    val phase: String = "NONE",
    /** 참여 번호 앞 8자리(아직 서버 계정이 없으면 null) */
    val pid: String? = null,
    val sentRides: Int = 0,
    val queued: Int = 0,
    val rejected: Int = 0,
    val lastError: String? = null,
    val withdrawResult: String? = null,
    val wifiOnly: Boolean = false,
    val canProfile: Boolean = false,
    val health: Boolean = false,
)

enum class UiAction {
    TOGGLE, OPEN_OVERLAY, OPEN_DIAG, OPEN_NOTIF_SETTINGS, OPEN_SURVEY, INSTALL_UPDATE, ALLOW_UNKNOWN,
    CHECK_UPDATE, RESEARCH_ON_REQUEST, EXPORT, CLEAR, ADD_TILE, BATTERY, BATTERY_SAMSUNG, ONBOARDING,
    LINK_SOURCE, LINK_RESEARCH, LINK_PROTOCOL, LINK_RELEASES, SETTINGS_CHANGED, TAB_CHANGED,
    OPEN_BREATH, LINK_EFFICACY, CLEAR_PATTERN,
    HOME_ONSET, CORRECT_CTX, UPDATE_BANNER, AI_CLEAR, LINK_AI,
    STUDY_JOIN, STUDY_SENT, STUDY_PROFILE, STUDY_RETRY, STUDY_WITHDRAW, LINK_PRIVACY,
    UNDO_STOP, RIDE_SHARE, RIDE_DELETE,
}

class MainUi(
    val root: View,
    private val prefs: Prefs,
    private val onAction: (UiAction) -> Unit,
    private val onAutoUpdate: (Boolean) -> Unit = {},
    private val onWifiOnly: (Boolean) -> Unit = {},
    private val onStudyWifi: (Boolean) -> Unit = {},
    /** v0.12.0 넓은 화면 두 칸(홈 | 내 기록): Adaptive.applyMain 이 만든 묶음. null 이면 한 칸 */
    private val dualPane: View? = null,
) {
    private val ctx: Context = root.context
    private val dp = ctx.resources.displayMetrics.density
    private var binding = false
    private val presetButtons = linkedMapOf<String, RadioButton>()
    private val smoother = StatusSmoother()
    private var lastStatus: HomeStatus? = null
    private var lastState: MainState? = null

    private fun <T : View> v(id: Int): T = root.findViewById(id)

    // ---------- 탭 ----------
    // v0.8.0: 홈 · 내 기록 · 도움말 · 설정(관례대로 설정은 맨 끝). docs/UX.md 'v0.8.0 탭 다시 정리'.
    private val tabs = listOf(R.id.navHome, R.id.navResearch, R.id.navInfo, R.id.navSettings).map { v<TextView>(it) }
    private val pages = listOf(R.id.tabHome, R.id.tabResearch, R.id.tabInfo, R.id.tabSettings).map { v<View>(it) }
    private val tabNames get() = listOf(T.r("홈", "Home"), T.r("내 기록", "My records"), T.r("도움말", "Help"), T.r("설정", "Settings"))
    var tab = 0
        private set

    private val seekSize: SeekBar
    private val seekCount: SeekBar
    private val seekOpacity: SeekBar
    private val seekSens: SeekBar

    init {
        tabs.forEachIndexed { i, t ->
            t.setOnClickListener { selectTab(i) }
            t.accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                    info.collectionItemInfo = AccessibilityNodeInfo.CollectionItemInfo.obtain(0, 1, i, 1, false, host.isSelected)
                    if (Build.VERSION.SDK_INT >= 30) info.stateDescription = if (host.isSelected) T.r("선택됨", "Selected") else null
                }
            }
        }
        v<View>(R.id.bottomNav).accessibilityDelegate = object : View.AccessibilityDelegate() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.collectionInfo = AccessibilityNodeInfo.CollectionInfo.obtain(1, 4, false,
                    AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE)
            }
        }
        if (Build.VERSION.SDK_INT >= 28) pages.forEachIndexed { i, p -> p.accessibilityPaneTitle = tabNames[i] }

        // ---------- 홈 ----------
        v<View>(R.id.btnToggle).apply {
            setOnClickListener { onAction(UiAction.TOGGLE) }
            // 화면 낭독기에 '버튼'으로 읽히게(카드 모양이지만 누르는 것)
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
        }
        click(R.id.btnUndo, UiAction.UNDO_STOP)
        val chips = v<FlowLayout>(R.id.presetChips)
        // 홈 칩은 짧은 이름(두 줄 안에 다 보이게). 전체 이름은 설명 줄과 설정 탭에.
        val all = Presets.ALL.map { it.id to (SHORT[it.id] ?: it.label) } + (Presets.CUSTOM to T.r("직접 설정", "Custom"))
        for ((id, label) in all) {
            val rb = RadioButton(ctx, null, 0, R.style.Bd_Chip).apply {
                text = label
                Presets.byId(id)?.let { contentDescription = it.label }
                this.id = View.generateViewId()
            }
            chips.addView(rb)
            presetButtons[id] = rb
            rb.setOnClickListener {
                if (id == Presets.CUSTOM) { selectTab(TAB_SETTINGS); syncControls(); return@setOnClickListener }
                Presets.byId(id)?.let { prefs.applyPreset(it) }
                syncControls()
                onAction(UiAction.SETTINGS_CHANGED)
            }
        }
        v<Button>(R.id.labelPresets).setOnClickListener { presetsOpen = !presetsOpen; syncPresetFold() }
        v<Button>(R.id.btnNotice).setOnClickListener { noticeAction?.let(onAction) }
        click(R.id.btnUpdateBanner, UiAction.UPDATE_BANNER)
        click(R.id.btnHomeOnset, UiAction.HOME_ONSET)
        click(R.id.btnHomeCorrect, UiAction.CORRECT_CTX)
        Fold.info(v(R.id.btnForecastInfo), T.r("멀미 예보", "Sickness forecast")) { forecastInfo }

        // ---------- 설정 ----------
        seekSize = bindSeek(R.id.seekSize, R.id.labelSize, Presets.SIZE_RANGE, { T.r("크기 ${it}dp", "Size ${it}dp") }) { prefs.dotSizeDp = it }
        seekCount = bindSeek(R.id.seekCount, R.id.labelCount, Presets.COUNT_RANGE, { T.r("한 줄에 ${it}개", "$it per row") }) { prefs.dotCount = it }
        seekOpacity = bindSeek(R.id.seekOpacity, R.id.labelOpacity, Presets.OPACITY_RANGE, { T.r("진하기 $it%", "Opacity $it%") }) { prefs.opacityPct = it }
        seekSens = bindSeek(R.id.seekSens, R.id.labelSens, Presets.SENS_RANGE, { T.r("민감도 $it%", "Sensitivity $it%") }) { prefs.sensitivityPct = it }
        v<Switch>(R.id.swAutoHide).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.autoHide = c; syncControls(); onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swPosture).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) prefs.postureNudge = c
        }
        v<Switch>(R.id.swFrameDots).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.frameDots = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swAutoContext).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.autoContext = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swHorizon).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.horizon = c; syncControls(); onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Button>(R.id.btnReset).setOnClickListener { prefs.applyPreset(Presets.DEFAULT); syncControls(); onAction(UiAction.SETTINGS_CHANGED) }
        v<Switch>(R.id.swAutoUpdate).setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> if (!binding) onAutoUpdate(c) }
        v<Switch>(R.id.swWifiOnly).setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> if (!binding) onWifiOnly(c) }
        click(R.id.btnBgSetup, UiAction.BATTERY)
        click(R.id.btnBgSamsung, UiAction.BATTERY_SAMSUNG)
        click(R.id.btnUpdateCheck, UiAction.CHECK_UPDATE)
        click(R.id.btnUpdateAllow, UiAction.ALLOW_UNKNOWN)
        click(R.id.btnUpdateInstall, UiAction.INSTALL_UPDATE)
        // v0.8.0 점 모양 실험·예보만·설문 최소화
        v<Switch>(R.id.swDepth).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.depthDots = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swNightTunnel).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.visibilityAdapt = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swRideRecord).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.rideRecord = c; onAction(UiAction.SETTINGS_CHANGED); lastState?.let { render(it) } }
        }
        click(R.id.btnRideShare, UiAction.RIDE_SHARE)
        click(R.id.btnRideDelete, UiAction.RIDE_DELETE)
        v<Switch>(R.id.swSystemDots).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.systemDots = c; onAction(UiAction.SETTINGS_CHANGED); lastState?.let { render(it) } }
        }
        // 2026-12-17 XR 안경 카드(XR 기기에서만 보임)
        v<Switch>(R.id.swXrHorizon).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.horizonLine = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<Switch>(R.id.swXrSeeThrough).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.seeThrough = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        v<android.widget.RadioGroup>(R.id.rgQuick).setOnCheckedChangeListener { _, id ->
            if (!binding) prefs.quickEvery = if (id == R.id.rbQuickAll) 1 else 5
        }
        v<Switch>(R.id.swDetailSurvey).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) prefs.detailSurvey = c
        }
        // v0.9.0 탑승 후 질문(선택, 기본 꺼짐)
        v<Switch>(R.id.swAskAfter).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.askAfterRide = c; syncControls(); lastState?.let { render(it) } }
        }
        click(R.id.btnProfile, UiAction.STUDY_PROFILE)
        v<Switch>(R.id.swTailor).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.tailor = c; onAction(UiAction.SETTINGS_CHANGED) }
        }
        click(R.id.btnAiClear, UiAction.AI_CLEAR)

        // ---------- 연구 ----------
        v<Switch>(R.id.swResearch).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (binding) return@setOnCheckedChangeListener
            if (c && !prefs.researchEnabled) onAction(UiAction.RESEARCH_ON_REQUEST)
            else { prefs.researchEnabled = c; lastState?.let { render(it) } }
        }
        v<Switch>(R.id.swRandomize).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.researchRandomize = c; lastState?.let { render(it) } }
        }
        v<RadioButton>(R.id.rbCuesOn).setOnCheckedChangeListener { _, c -> if (c && !binding) prefs.researchCuesOn = true }
        v<RadioButton>(R.id.rbCuesOff).setOnCheckedChangeListener { _, c -> if (c && !binding) prefs.researchCuesOn = false }
        click(R.id.btnSurvey, UiAction.OPEN_SURVEY)
        click(R.id.btnExport, UiAction.EXPORT)
        click(R.id.btnClear, UiAction.CLEAR)
        click(R.id.btnProtocol, UiAction.LINK_PROTOCOL)
        click(R.id.btnEffectStart, UiAction.RESEARCH_ON_REQUEST)
        click(R.id.btnStudyJoin, UiAction.STUDY_JOIN)
        click(R.id.btnStudySent, UiAction.STUDY_SENT)
        click(R.id.btnStudyProfile, UiAction.STUDY_PROFILE)
        click(R.id.btnStudyRetry, UiAction.STUDY_RETRY)
        click(R.id.btnStudyWithdraw, UiAction.STUDY_WITHDRAW)
        click(R.id.btnStudyPrivacy, UiAction.LINK_PRIVACY)
        v<Switch>(R.id.swStudyWifi).setOnCheckedChangeListener { _: CompoundButton, c: Boolean -> if (!binding) onStudyWifi(c) }

        // v0.10.0 내 기록: 긴 근거·한계 문장은 "자세히 ▸" 안에(기본 접힘)
        Fold.bind(v(R.id.btnModelMore), v(R.id.txtModelDetails))
        Fold.bind(v(R.id.btnTailorMore), v(R.id.boxTailorMore))
        Fold.bind(v(R.id.btnPatternMore), v(R.id.boxPatternMore))
        Fold.bind(v(R.id.btnEffectMore), v(R.id.txtEffectDetails))
        Fold.bind(v(R.id.btnResearchMore), v(R.id.txtResearchMore))
        Fold.bind(v(R.id.btnStudyMore), v(R.id.txtStudyDetail))

        // ---------- 정보 ----------
        click(R.id.btnDiag, UiAction.OPEN_DIAG)
        click(R.id.btnAddTile, UiAction.ADD_TILE)
        click(R.id.btnBattery, UiAction.BATTERY)
        click(R.id.btnNotifSettings, UiAction.OPEN_NOTIF_SETTINGS)
        click(R.id.btnOnboarding, UiAction.ONBOARDING)
        click(R.id.btnLinkSource, UiAction.LINK_SOURCE)
        click(R.id.btnLinkResearch, UiAction.LINK_RESEARCH)
        click(R.id.btnLinkEfficacy, UiAction.LINK_EFFICACY)
        click(R.id.btnLinkAi, UiAction.LINK_AI)
        click(R.id.btnBreath, UiAction.OPEN_BREATH)
        click(R.id.btnPatternClear, UiAction.CLEAR_PATTERN)
        click(R.id.btnLinkProtocol, UiAction.LINK_PROTOCOL)
        click(R.id.btnLinkReleases, UiAction.LINK_RELEASES)
        click(R.id.btnLinkPrivacy, UiAction.LINK_PRIVACY)

        selectTab(0, announce = false)
        syncControls()
    }

    private fun click(id: Int, a: UiAction) = v<View>(id).setOnClickListener { onAction(a) }

    fun selectTab(i0: Int, announce: Boolean = true) {
        // 두 칸 모드: 내 기록은 홈 오른쪽에 늘 보이므로 '내 기록'을 고르면 홈(두 칸)으로.
        // (테이블톱의 위·아래 나눔은 홈만 담으므로 해당 없음 — 내 기록이 두 칸 묶음 안에 있을 때만)
        val beside = dualPane != null && pages[1].parent === dualPane
        val i = if (beside && i0 == 1) 0 else i0
        tab = i
        val shown = if (beside && i == 0) setOf(0, 1) else setOf(i)
        pages.forEachIndexed { k, p -> p.visibility = if (k in shown) View.VISIBLE else View.GONE }
        dualPane?.visibility = if (i == 0) View.VISIBLE else View.GONE
        tabs.forEachIndexed { k, t -> t.isSelected = k == i }
        if (announce) onAction(UiAction.TAB_CHANGED)
    }

    fun setResearchSwitch(on: Boolean) {
        binding = true; v<Switch>(R.id.swResearch).isChecked = on; binding = false
    }

    /** 저장된 값 → 설정 컨트롤·홈 칩 */
    fun syncControls() {
        binding = true
        setSeek(seekSize, Presets.SIZE_RANGE, prefs.dotSizeDp)
        setSeek(seekCount, Presets.COUNT_RANGE, prefs.dotCount)
        setSeek(seekOpacity, Presets.OPACITY_RANGE, prefs.opacityPct)
        setSeek(seekSens, Presets.SENS_RANGE, prefs.sensitivityPct)
        v<Switch>(R.id.swAutoHide).isChecked = prefs.autoHide
        v<Switch>(R.id.swHorizon).isChecked = prefs.horizon
        v<Switch>(R.id.swAutoContext).isChecked = prefs.autoContext
        v<Switch>(R.id.swFrameDots).isChecked = prefs.frameDots
        v<Switch>(R.id.swPosture).isChecked = prefs.postureNudge
        v<Switch>(R.id.swDepth).isChecked = prefs.depthDots
        v<Switch>(R.id.swNightTunnel).isChecked = prefs.visibilityAdapt
        v<Switch>(R.id.swRideRecord).isChecked = prefs.rideRecord
        v<Switch>(R.id.swSystemDots).isChecked = prefs.systemDots
        v<Switch>(R.id.swXrHorizon).isChecked = prefs.horizonLine
        v<Switch>(R.id.swXrSeeThrough).isChecked = prefs.seeThrough
        v<android.widget.RadioGroup>(R.id.rgQuick).check(if (prefs.quickEvery == 1) R.id.rbQuickAll else R.id.rbQuick5)
        v<Switch>(R.id.swDetailSurvey).isChecked = prefs.detailSurvey
        v<Switch>(R.id.swAskAfter).isChecked = prefs.askAfterRide
        // 세부 옵션은 스위치를 켰을 때만 보인다(꺼짐 = 아무것도 묻지 않음)
        v<View>(R.id.boxAskOptions).visibility = if (prefs.askAfterRide) View.VISIBLE else View.GONE
        v<TextView>(R.id.txtAskAfter).text = if (prefs.askAfterRide) T.r("답하지 않아도 괜찮아요", "Answering is optional")
        else T.r("꺼짐, 아무것도 묻지 않아요", "Off, no questions asked")
        v<Switch>(R.id.swTailor).isChecked = prefs.tailor
        val cur = prefs.currentPresetId()
        for ((id, rb) in presetButtons) {
            rb.isChecked = id == cur
            // '직접 설정' 칩은 값을 직접 바꿨을 때만 보인다(누르면 설정 탭으로).
            if (id == Presets.CUSTOM) rb.visibility = if (cur == Presets.CUSTOM) View.VISIBLE else View.GONE
        }
        val p = Presets.byId(cur)
        // v0.10.0 홈 칩 아래 설명 줄은 없앴다 — 칩 낭독(전체 이름)과 설정 탭이 말한다.
        v<TextView>(R.id.txtSettingsPreset).text = T.r("지금: ${p?.label ?: "직접 설정"}", "Now: ${p?.label ?: "Custom"}")
        v<TextView>(R.id.txtSettingsPresetDesc).text = p?.description ?: T.r("홈에서 상황을 고르면 바뀌어요", "Changes when you pick a situation on Home")
        binding = false
        bindSettingsFolds()
    }

    /**
     * v0.10.0 글 줄이기: 설정·도움말 카드의 '자세히 ▸'와 ⓘ. 처음 [syncControls] 때 한 번만 연결한다
     * (다시 연결하면 펼친 것이 접히므로).
     */
    private var settingsFoldsBound = false
    private fun bindSettingsFolds() {
        if (settingsFoldsBound) return
        settingsFoldsBound = true
        Fold.bind(v(R.id.btnFoldDisplay), v(R.id.txtFoldDisplay))
        Fold.bind(v(R.id.btnFoldExperiment), v(R.id.txtFoldExperiment))
        Fold.bind(v(R.id.btnFoldTips), v(R.id.txtFoldTips))
        Fold.bind(v(R.id.btnFoldDiag), v(R.id.txtFoldDiag))
        Fold.info(v(R.id.btnUpdateInfo), T.r("인터넷을 쓰는 곳", "Where the internet is used")) { UPDATE_INTERNET_INFO }
    }

    // ---------- 그리기 ----------
    private var noticeAction: UiAction? = null

    fun render(s: MainState, nowMs: Long = System.currentTimeMillis()) {
        lastState = s
        renderHome(s, nowMs)
        renderSettings(s)
        renderResearch(s)
        renderStudy(s.study)
        renderAi(s)
        v<TextView>(R.id.txtInfoVersion).text = "RideDots ${s.versionName}"
    }

    private fun renderHome(s: MainState, nowMs: Long) {
        val i = s.home
        v<TextView>(R.id.txtHomeVersion).text = "v${s.versionName}"
        val status = smoother.update(HomeModel.status(i), nowMs)
        val t = HomeModel.toggle(i, status)
        val f = s.forecast
        // v0.10.0: 토글 카드엔 상태 한 줄만(게이지·예보는 아래 예보 카드 하나로). 간이 센서만 짧게 덧붙인다.
        val body = listOfNotNull(t.statusBody, if (i.running && s.fallback) T.r("간이 센서라 정확도가 낮아요", "Basic sensor, lower accuracy") else null).joinToString("\n")
        val (bg, icon) = when (t.action) {
            ToggleAction.START -> R.drawable.bd_btn_yellow to R.drawable.ic_play
            ToggleAction.PERMISSION -> R.drawable.bd_btn_yellow to R.drawable.ic_st_lock
            ToggleAction.STOP -> when (t.tone) {
                ToggleTone.PINK -> R.drawable.bd_btn_pink
                ToggleTone.SKY -> R.drawable.bd_btn_sky
                else -> R.drawable.bd_btn_lime
            } to R.drawable.ic_stop
        }
        val ink = ctx.getColor(R.color.bd_on_accent)
        v<View>(R.id.btnToggle).apply {
            setBackgroundResource(bg)
            contentDescription = when (t.action) {
                ToggleAction.START -> T.r("멀미 점 시작. ${t.sub}", "Start RideDots. ${t.sub}")
                ToggleAction.PERMISSION -> T.r("권한을 켜고 멀미 점 시작", "Allow permission and start RideDots")
                ToggleAction.STOP -> T.r("켜져 있어요. 누르면 정지해요. 지금: ${t.statusTitle}", "Running. Tap to stop. Now: ${t.statusTitle}")
            }
        }
        v<ImageView>(R.id.imgToggle).apply { setImageResource(icon); setColorFilter(ink) }
        v<TextView>(R.id.txtToggleTitle).apply { text = t.title; setTextColor(ink) }
        v<TextView>(R.id.txtToggleSub).apply { text = t.sub; setTextColor(ink) }
        val titleView = v<TextView>(R.id.txtStatusTitle)
        val stTitle = t.statusTitle.orEmpty()
        if (titleView.text.toString() != stTitle) {
            // 작은 상태끼리 바뀔 때는 낭독하지 않는다(라이브 영역 폭주 방지).
            val prev = lastStatus
            titleView.accessibilityLiveRegion =
                if (prev != null && !prev.major && !status.major) View.ACCESSIBILITY_LIVE_REGION_NONE
                else View.ACCESSIBILITY_LIVE_REGION_POLITE
            titleView.text = stTitle
        }
        lastStatus = status
        titleView.setTextColor(ink)
        titleView.visibility = if (t.statusTitle == null) View.GONE else View.VISIBLE
        v<TextView>(R.id.txtStatusBody).apply {
            text = body; setTextColor(ink)
            visibility = if (body.isBlank()) View.GONE else View.VISIBLE
        }
        if (i.running) hideUndo()

        // v0.8.0 새 버전 배너(맨 위)
        val banner = HomeModel.banner(i)
        v<Button>(R.id.btnUpdateBanner).apply {
            visibility = if (banner == null) View.GONE else View.VISIBLE
            text = banner?.text
            isEnabled = !(banner?.installNow == true && s.installing)
        }
        bannerInstall = banner?.installNow == true

        // '예보만' 모드엔 점 설정 칩이 필요 없다.
        v<View>(R.id.labelPresets).visibility = if (i.systemDots) View.GONE else View.VISIBLE
        presetsHidden = i.systemDots
        syncPresetFold()

        renderForecast(f, i.running)

        // 알림 카드
        val kind = HomeModel.notice(i)
        val card = v<View>(R.id.cardNotice)
        card.visibility = if (kind == null) View.GONE else View.VISIBLE
        noticeAction = null
        if (kind != null) {
            val n = noticeContent(kind, i)
            card.setBackgroundResource(n.bg)
            v<ImageView>(R.id.imgNotice).setImageResource(n.icon)
            v<TextView>(R.id.txtNoticeTitle).text = n.title
            v<TextView>(R.id.txtNoticeBody).apply { text = n.body; visibility = if (n.body.isBlank()) View.GONE else View.VISIBLE }
            v<Button>(R.id.btnNotice).apply {
                visibility = if (n.button == null) View.GONE else View.VISIBLE
                text = n.button
                isEnabled = !(kind == NoticeKind.UPDATE_READY && s.installing)
            }
            noticeAction = n.action
        }

    }

    /** v0.10.0 예보 카드: 신호등 3칸 + 큰 글자 + 배지. 설명·고지는 ⓘ 창([ForecastCard.body]). */
    private fun renderForecast(f: ForecastCard, running: Boolean) {
        v<TextView>(R.id.txtForecastTitle).text = f.title
        v<TextView>(R.id.txtForecastBadge).apply {
            text = f.badge; visibility = if (f.badge.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val live = running && f.level >= 0
        v<View>(R.id.rowMeter).visibility = if (live) View.VISIBLE else View.GONE
        if (live) {
            val names = meterNames()
            val fills = listOf(R.color.bd_lime, R.color.bd_yellow, R.color.bd_pink)
            for (k in 0..2) v<TextView>(listOf(R.id.meter0, R.id.meter1, R.id.meter2)[k]).apply {
                val on = k == f.level
                // 지금 칸: 색 + 굵은 테두리 + ● 표시 + 굵은 글자. 나머지: 테두리만 옅게(색만으로 구분하지 않게)
                text = if (on) "● ${names[k]}" else names[k]
                setTypeface(null, if (on) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
                setTextColor(ctx.getColor(if (on) R.color.bd_on_accent else R.color.bd_ink_muted))
                background = android.graphics.drawable.GradientDrawable().apply {
                    // 칸 사이 틈·칸별 테두리 없이 한 줄 게이지(바깥 테두리는 rowMeter) — 칸이 버튼처럼 보이지 않게(5초 테스트)
                    setColor(ctx.getColor(if (on) fills[k] else R.color.bd_disabled))
                    // v0.11.0 색약(적록)에선 분홍·라임이 회색처럼 보인다 → 지금 칸만 굵은 테두리(모양으로도 구분)
                    if (on) setStroke((3 * dp).toInt(), ctx.getColor(R.color.bd_ink))
                }
            }
        }
        val big = if (running) f.big else ""
        v<TextView>(R.id.txtForecastBig).apply { text = big; visibility = if (big.isBlank()) View.GONE else View.VISIBLE }
        val sub = if (running) f.bigSub else (f.bigSub.ifBlank { T.r("켜고 타면 1분마다 알려요", "Turn on when you ride for updates every minute") })
        v<TextView>(R.id.txtForecastBody).apply {
            text = sub
            // v0.15.0: 큰 글자와 작은 글 사이가 붙어 보이던 것(예: '재는 중1분쯤'). 다시 넣어 줘야 간격이 실제로 반영된다.
            val gap = if (big.isBlank()) 0 else (10 * dp).toInt()
            val lp = layoutParams as android.view.ViewGroup.MarginLayoutParams
            if (lp.marginStart != gap || lp.leftMargin != gap) { lp.marginStart = gap; lp.leftMargin = gap; layoutParams = lp }
        }
        // 낭독: 신호등 칸은 읽지 않고 카드 한 문장으로
        v<View>(R.id.rowForecastBig).contentDescription = if (live) T.r("멀미 예보 ${meterNames()[f.level]}. $big $sub. ${f.badge.orEmpty()}", "Sickness forecast ${meterNames()[f.level]}. $big $sub. ${f.badge.orEmpty()}") else null
        v<TextView>(R.id.txtForecastReason).apply {
            val r = if (running) f.reason else null
            text = r?.let { T.r("왜? $it", "Why? $it") }; visibility = if (r.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        val learn = v<android.widget.LinearLayout>(R.id.boxLearn)
        if (!running && f.learnTotal > 0) {
            learn.visibility = View.VISIBLE
            io.github.manaofacsha.ridedots.ui.widget.Bars.fill(learn, listOf(io.github.manaofacsha.ridedots.ui.widget.Bars.Bar(
                T.r("불편 기록", "Sick taps"), f.learnDone.toDouble() / f.learnTotal, "${f.learnDone}/${f.learnTotal}", R.color.bd_sky,
                desc = T.r("학습: '불편할 때 누르기' 기록 ${f.learnDone}/${f.learnTotal}번", "Learning: 'I feel sick' tapped ${f.learnDone}/${f.learnTotal}"))))
        } else learn.visibility = View.GONE
        forecastInfo = f.body
        v<View>(R.id.rowRideButtons).visibility = if (f.riding && running) View.VISIBLE else View.GONE
        // '불편해요'는 앱이 하는 말로 읽혔다(5초 테스트 2차) → '불편할 때 누르기'
        v<Button>(R.id.btnHomeOnset).apply {
            text = if (f.onsetMarked) T.r("호흡하기", "Breathe") else T.r("불편할 때 누르기", "I feel sick")
            contentDescription = if (f.onsetMarked) T.r("호흡하기 열기", "Open Breathe") else T.r("불편할 때 누르기, 지금 불편하다고 기록해요", "I feel sick, records that you feel sick now")
        }
        // '탈것 고치기'는 '차를 고친다'로 읽혔다(5초 테스트) → 지금 탈것을 보여 주고 누르면 바꾼다
        v<Button>(R.id.btnHomeCorrect).apply {
            text = f.vehicle?.let { T.r("탈것: $it", "Vehicle: $it") } ?: T.r("탈것 고르기", "Choose vehicle")
            contentDescription = (f.vehicle?.let { T.r("지금 탈것은 $it. ", "Vehicle now: $it. ") } ?: "") + T.r("누르면 탈것을 바꿔요", "Tap to change vehicle")
        }
    }

    private var forecastInfo = ""

    /** v0.10.0 상황 칩 접기: 닫혀 있으면 "지금 상황: 기본 ▾" 한 줄만 */
    private var presetsOpen = false
    private var presetsHidden = false
    private fun syncPresetFold() {
        val cur = prefs.currentPresetId()
        val name = SHORT[cur] ?: Presets.byId(cur)?.label ?: T.r("직접 설정", "Custom")
        v<Button>(R.id.labelPresets).apply {
            text = T.r("지금 상황: $name", "Situation: $name") + if (presetsOpen) " ▴" else " ▾"
            contentDescription = T.r("지금 상황 $name. ", "Situation $name. ") + if (presetsOpen) T.r("누르면 접어요", "Tap to collapse") else T.r("누르면 바꿔요", "Tap to change")
        }
        v<View>(R.id.presetChips).visibility = if (presetsOpen && !presetsHidden) View.VISIBLE else View.GONE
    }

    // ---------- v0.9.0 정지 되돌리기 ----------
    private val hideUndoRunnable = Runnable { hideUndo() }

    /** 홈 토글로 막 껐을 때 6초 동안 '다시 켜기'. 확인 창 없이 바로 끄되 실수는 한 번에 되돌린다. */
    fun showUndo(ms: Long = UNDO_MS) {
        val bar = v<View>(R.id.barUndo)
        v<TextView>(R.id.txtUndo).text = T.r("멈췄어요. 실수였나요?", "Stopped. Was that a mistake?")
        bar.visibility = View.VISIBLE
        bar.removeCallbacks(hideUndoRunnable)
        if (ms > 0) bar.postDelayed(hideUndoRunnable, ms)
    }

    fun hideUndo() {
        val bar = v<View>(R.id.barUndo)
        bar.removeCallbacks(hideUndoRunnable)
        bar.visibility = View.GONE
    }

    /** 배너를 누르면 설치(true) / 타는 중이라 안내만(false) */
    var bannerInstall = false
        private set

    private fun bars(id: Int, list: List<ShortText.BarData>) {
        val box = v<android.widget.LinearLayout>(id)
        box.visibility = if (list.isEmpty()) View.GONE else View.VISIBLE
        val colors = listOf(R.color.bd_yellow, R.color.bd_lime, R.color.bd_pink, R.color.bd_sky)
        io.github.manaofacsha.ridedots.ui.widget.Bars.fill(box, list.map {
            io.github.manaofacsha.ridedots.ui.widget.Bars.Bar(it.label, it.fraction, it.value, colors[it.tone], it.strong, it.desc)
        })
    }

    /** 접힌 상세가 비어 있으면 '자세히' 버튼도 숨긴다 */
    private fun moreVisible(btn: Int, hasDetails: Boolean) {
        v<View>(btn).visibility = if (hasDetails) View.VISIBLE else View.GONE
    }

    private fun renderAi(s: MainState) {
        // 내 예보: 한 줄 + 학습 막대. 자세히 = 예전 설명 + 점검 수치 + 한계(지우지 않음)
        val m = s.ai?.let { ShortText.model(it) } ?: ShortText.Card(s.modelHeadline.substringBefore('.').take(24))
        v<TextView>(R.id.txtModelHeadline).text = m.line
        bars(R.id.boxModelBars, m.bars)
        v<TextView>(R.id.txtModelDetails).text = (listOf(s.modelHeadline) + s.modelDetails.map { "• $it" }).filter { it.isNotBlank() }.joinToString("\n")
        moreVisible(R.id.btnModelMore, s.modelHeadline.isNotBlank() || s.modelDetails.isNotEmpty())

        val t = s.ai?.let { ShortText.tailor(it.bandit, s.tailorPaused) } ?: ShortText.Card(s.tailorHeadline.substringBefore('.').take(24))
        v<TextView>(R.id.txtTailorHeadline).text = t.line
        bars(R.id.boxTailorBars, t.bars)
        v<TextView>(R.id.txtTailorCaption).apply {
            visibility = if (t.bars.isEmpty()) View.GONE else View.VISIBLE
            text = if (t.few) T.r("막대가 길수록 나에게 잘 맞아요. 아직 탄 횟수가 적어요 (추정)", "Longer bar means a better fit. Few rides so far (estimate)")
            else T.r("막대가 길수록 나에게 잘 맞아요 (추정)", "Longer bar means a better fit (estimate)")
        }
        v<TextView>(R.id.txtTailorDetails).apply {
            text = (listOf(s.tailorHeadline) + s.tailorDetails.map { "• $it" }).filter { it.isNotBlank() }.joinToString("\n")
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        v<View>(R.id.btnAiClear).visibility = if (s.aiHasData) View.VISIBLE else View.GONE
    }

    /** 탭 아이콘 오른쪽 위 점 배지(새 버전·설문 대기). 아이콘은 그대로 두고 앞(foreground)에 점만 그린다(아이콘 색조와 섞이지 않게). */
    private fun setBadge(index: Int, on: Boolean, desc: String?) {
        val t = tabs[index]
        t.foreground = if (on) BadgeDot(ctx.getColor(R.color.bd_pink), ctx.getColor(R.color.bd_ink), dp) else null
        t.contentDescription = if (on) desc else null
    }

    /** 탭 가운데 아이콘(위쪽 24dp)의 오른쪽 위에 지름 10dp 분홍 점 + 테두리 */
    private class BadgeDot(private val fillColor: Int, private val ring: Int, private val dp: Float) : android.graphics.drawable.Drawable() {
        private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        override fun draw(c: android.graphics.Canvas) {
            val b = bounds
            val cx = b.exactCenterX() + 13 * dp
            val cy = b.top + 9 * dp
            paint.style = android.graphics.Paint.Style.FILL; paint.color = ring
            c.drawCircle(cx, cy, 6.5f * dp, paint)
            paint.color = fillColor
            c.drawCircle(cx, cy, 5f * dp, paint)
        }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java")
        override fun getOpacity() = android.graphics.PixelFormat.TRANSLUCENT
    }

    private data class Notice(val bg: Int, val icon: Int, val title: String, val body: String, val button: String?, val action: UiAction?)

    // v0.10.0: 제목 한 줄 + 보조 한 줄(≤ 약 20자) + 동사 버튼
    private fun noticeContent(k: NoticeKind, i: HomeInputs): Notice = when (k) {
        NoticeKind.PROBLEM -> Notice(R.drawable.bd_card_pink, R.drawable.ic_st_warn,
            T.r("지난번에 점이 멈췄어요", "Dots stopped last time"), i.lastProblem ?: "",
            T.r("진단 보기", "View diagnostics"), UiAction.OPEN_DIAG)
        NoticeKind.NOTIF_OFF -> Notice(R.drawable.bd_card_yellow, R.drawable.ic_bell,
            T.r("알림이 꺼져 있어요", "Notifications are off"), T.r("끌 때는 위 카드나 타일을 써요", "Use the card above or the tile to stop"),
            T.r("알림 켜기", "Turn on"), UiAction.OPEN_NOTIF_SETTINGS)
        NoticeKind.BATTERY_OFF -> Notice(R.drawable.bd_card_pink, R.drawable.ic_battery,
            T.r("점이 멈출 수 있어요", "Dots may stop"), T.r("배터리 설정에서 허용해 주세요", "Allow it in battery settings"),
            T.r("허용하기", "Allow"), UiAction.BATTERY)
        NoticeKind.SURVEY -> Notice(R.drawable.bd_card_sky, R.drawable.ic_survey,
            T.r("설문 ${i.pendingSurveys}건", "${i.pendingSurveys} survey(s)"), T.r("1분이면 돼요", "Takes 1 minute"),
            T.r("답하기", "Answer"), UiAction.OPEN_SURVEY)
        NoticeKind.UPDATE_READY -> Notice(R.drawable.bd_card_lime, R.drawable.ic_update,
            T.r("새 버전 ${i.updateReadyName}", "Version ${i.updateReadyName}"), T.r("앱이 잠깐 닫혔다 열려요", "The app restarts briefly"),
            T.r("설치", "Install"), UiAction.INSTALL_UPDATE)
        NoticeKind.UPDATE_AFTER_RIDE -> Notice(R.drawable.bd_card_lime, R.drawable.ic_update,
            T.r("새 버전 ${i.updateReadyName}", "Version ${i.updateReadyName}"), T.r("내린 뒤 정지하고 설치해요", "Stop after your ride, then install"),
            null, null)
    }

    /** v0.17.0 주행 기록 상태 한 줄 + 공유·지우기 버튼(기록이 있을 때만). */
    private fun renderRideRecording() {
        val files = io.github.manaofacsha.ridedots.research.RideRecorder.list(java.io.File(ctx.filesDir, io.github.manaofacsha.ridedots.research.RideRecorder.DIR))
        val rec = io.github.manaofacsha.ridedots.service.CueService.recordingFile
        val mb = files.sumOf { it.length() } / 1_000_000.0
        val status = when {
            rec != null -> {
                val min = ((System.currentTimeMillis() - io.github.manaofacsha.ridedots.service.CueService.recordingSinceMs) / 60000).coerceAtLeast(0)
                T.r("● 지금 기록 중 (${min}분) · 이 폰에만 저장", "● Recording now (${min} min) · saved on this phone only")
            }
            files.isEmpty() -> if (prefs.rideRecord) T.r("점을 켜면 기록을 시작해요", "Recording starts when the dots are on") else ""
            else -> T.r("저장된 기록 ${files.size}개 (%.1f MB)".format(mb), "${files.size} saved recording(s) (%.1f MB)".format(mb))
        }
        v<TextView>(R.id.txtRideRecStatus).apply { text = status; visibility = if (status.isEmpty()) View.GONE else View.VISIBLE }
        val canShare = files.any { it.name != rec }
        v<View>(R.id.btnRideShare).visibility = if (canShare) View.VISIBLE else View.GONE
        v<View>(R.id.btnRideDelete).visibility = if (canShare) View.VISIBLE else View.GONE
    }

    private fun renderSettings(s: MainState) {
        // v0.15.0 플레이스토어판은 스토어가 업데이트한다(앱 안 업데이트 카드 숨김)
        if (!io.github.manaofacsha.ridedots.BuildConfig.SELF_UPDATE) v<View>(R.id.cardUpdate).visibility = View.GONE
        v<View>(R.id.cardXr).visibility = if (Xr.isXr(ctx)) View.VISIBLE else View.GONE
        renderRideRecording()
        // 백그라운드 실행 카드(맨 위): 상태 꼬리표 + 설정하기
        val bgOk = !s.home.batteryRestricted
        v<View>(R.id.cardBackground).setBackgroundResource(if (bgOk) R.drawable.bd_card_surface else R.drawable.bd_card_pink)
        v<TextView>(R.id.txtBgBadge).apply {
            text = if (bgOk) T.r("✓ 허용됨", "✓ Allowed") else T.r("✕ 안 됨", "✕ Not allowed")
            setBackgroundResource(if (bgOk) R.drawable.bd_card_lime else R.drawable.bd_card_surface)
            setTextColor(ctx.getColor(R.color.bd_ink)) // v0.11.0 꼬리표 면이 옅은 톤/흰 면 → 늘 테마 글자색
            contentDescription = if (bgOk) T.r("백그라운드 실행 허용됨", "Background running allowed") else T.r("백그라운드 실행 안 됨", "Background running not allowed")
        }
        val onCard = ctx.getColor(R.color.bd_ink) // 카드가 옅은 분홍/흰 면이라 테마 글자색
        v<TextView>(R.id.txtBgTitle).apply { setTextColor(onCard); compoundDrawableTintList = android.content.res.ColorStateList.valueOf(onCard) }
        v<TextView>(R.id.txtBgBody).apply {
            setTextColor(onCard)
            // v0.10.0 한 줄: 결과(점이 멈추나)만. 삼성은 경로 한 줄 더.
            text = (if (bgOk) T.r("다른 앱을 봐도 점이 멈추지 않아요", "Dots keep running while you use other apps") else T.r("점이 멈출 수 있어요. 뜨는 창에서 '허용'을 눌러요", "Dots may stop. Tap 'Allow' in the pop-up")) +
                (if (s.samsung) "\n${SystemActions.SAMSUNG_STEPS}" else "")
        }
        v<Button>(R.id.btnBgSetup).apply {
            text = if (bgOk) T.r("설정 보기", "View settings") else T.r("설정하기", "Set up")
            setBackgroundResource(if (bgOk) R.drawable.bd_btn_surface else R.drawable.bd_btn_yellow)
            setTextColor(ctx.getColorStateList(if (bgOk) R.color.bd_text_surface else R.color.bd_text_enabled))
        }
        v<View>(R.id.btnBgSamsung).visibility = if (s.samsung) View.VISIBLE else View.GONE

        binding = true
        v<TextView>(R.id.txtVersion).apply { text = "v${s.versionName}"; contentDescription = T.r("지금 버전 ${s.versionName}", "Current version ${s.versionName}") }
        v<Switch>(R.id.swAutoUpdate).isChecked = s.autoUpdate
        v<Switch>(R.id.swWifiOnly).apply { isChecked = s.wifiOnly; isEnabled = s.autoUpdate }
        binding = false
        val ready = s.home.updateReadyName
        v<TextView>(R.id.txtUpdateStatus).apply {
            // 바뀐 점은 앞 3줄만(전부는 도움말 > 문서 > 바뀐 점)
            val list = s.updateChanges.takeIf { it.isNotEmpty() && ready != null }
            val changes = list?.take(3)?.joinToString("\n") { "• $it" }?.let { if (list.size > 3) "$it\n" + T.r("그 밖에 ${list.size - 3}개", "and ${list.size - 3} more") else it }
            text = listOfNotNull(s.updateStatus.ifBlank { null }, changes?.let { T.r("바뀐 점\n$it", "What's new\n$it") }).joinToString("\n")
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        v<Button>(R.id.btnUpdateInstall).apply {
            visibility = if (ready != null) View.VISIBLE else View.GONE
            text = if (ready != null) T.r("설치 ($ready)", "Install ($ready)") else T.r("설치", "Install")
            isEnabled = !s.installing
        }
        v<View>(R.id.btnUpdateAllow).visibility =
            if (!s.canInstall && (ready != null || s.autoUpdate)) View.VISIBLE else View.GONE
    }

    private fun renderResearch(s: MainState) {
        val research = prefs.researchEnabled
        v<View>(R.id.cardEffect).setBackgroundResource(if (s.effectGood) R.drawable.bd_card_lime else R.drawable.bd_card_yellow)
        val e = ShortText.effect(s.effect)
        v<TextView>(R.id.txtEffectHeadline).text = if (s.effect == null && s.effectHeadline.isNotBlank()) s.effectHeadline.substringBefore('—').take(28) else e.line
        bars(R.id.boxEffectBars, e.bars)
        v<View>(R.id.txtEffectCaption).visibility = if (e.bars.isEmpty()) View.GONE else View.VISIBLE
        v<TextView>(R.id.txtEffectDetails).text = (listOf(s.effectHeadline.ifBlank {
            T.r("기록을 켜면 앱이 탑승마다 점을 켤지 끌지 무작위로 정하고, 탑승 후 질문(설정에서 켰을 때만)의 멀미 점수로 비교해요.",
                "With records on, the app randomly turns dots on or off for each ride and compares sickness scores from the after-ride questions (only if turned on in Settings).")
        }) + s.effectDetails.map { "• $it" }).joinToString("\n")
        v<View>(R.id.btnEffectStart).visibility = if (research) View.GONE else View.VISIBLE
        val pt = ShortText.pattern(s.pattern)
        v<TextView>(R.id.txtPatternHeadline).text = if (s.pattern == null && s.patternHeadline.isNotBlank()) s.patternHeadline.substringBefore('.').substringBefore('—').take(28) else pt.line
        bars(R.id.boxPatternBars, pt.bars)
        v<TextView>(R.id.txtPatternDetails).text = (listOf(s.patternHeadline) + s.patternDetails.map { "• $it" }).filter { it.isNotBlank() }.joinToString("\n")
        v<View>(R.id.btnPatternClear).visibility = if (s.patternHasData) View.VISIBLE else View.GONE
        binding = true
        v<Switch>(R.id.swResearch).isChecked = research
        v<Switch>(R.id.swRandomize).isChecked = prefs.researchRandomize
        v<RadioButton>(R.id.rbCuesOn).isChecked = prefs.researchCuesOn
        v<RadioButton>(R.id.rbCuesOff).isChecked = !prefs.researchCuesOn
        binding = false
        val pending = s.home.pendingSurveys
        // 연구를 꺼도 남은 기록·설문이 있으면 요약·내보내기·지우기는 보인다.
        val hasData = s.researchCount > 0 || pending > 0
        v<View>(R.id.researchBox).visibility = if (research || hasData) View.VISIBLE else View.GONE
        v<View>(R.id.cardCondition).visibility = if (research) View.VISIBLE else View.GONE
        v<View>(R.id.cardClear).visibility = if (hasData) View.VISIBLE else View.GONE
        v<TextView>(R.id.txtResearchIntro).visibility = if (research) View.GONE else View.VISIBLE
        v<View>(R.id.btnResearchMore).visibility = if (research) View.GONE else View.VISIBLE
        if (research) v<View>(R.id.txtResearchMore).visibility = View.GONE
        val randomize = prefs.researchRandomize
        v<View>(R.id.rgCondition).visibility = if (randomize) View.GONE else View.VISIBLE
        v<TextView>(R.id.txtCondition).text = if (randomize) {
            T.r("탑승마다 앱이 정하고 알림에 표시해요", "The app decides each ride and shows it in the notification")
        } else {
            T.r("직접 고르기. 무작위가 더 공정해요", "Choose yourself. Random is fairer")
        }
        v<TextView>(R.id.txtCount).text = T.r("탑승 ${s.researchCount}건", "${s.researchCount} rides")
        v<TextView>(R.id.txtSummary).text =
            T.r("점 보임 ${s.cuesShownRides}, 숨김 ${s.cuesHiddenRides}, 설문 ${s.surveyedRides}", "Dots shown ${s.cuesShownRides}, hidden ${s.cuesHiddenRides}, surveys ${s.surveyedRides}")
        v<Button>(R.id.btnSurvey).apply {
            visibility = if (pending > 0) View.VISIBLE else View.GONE
            text = T.r("설문 답하기 ($pending)", "Answer surveys ($pending)")
            contentDescription = T.r("지난 탑승 설문 ${pending}건 답하기", "Answer $pending survey(s) from past rides")
        }
        setBadge(TAB_RECORDS, pending > 0, T.r("내 기록, 설문 ${pending}건 대기 중", "My records, $pending survey(s) waiting"))
        setBadge(TAB_SETTINGS, s.home.updateReadyName != null, T.r("설정, 새 버전 준비됨", "Settings, new version ready"))
        // v0.14.0 회장 지시(2026-12-02 '연구 때문에 주객전도'): 점 켬/끔 비교(점이 효과 있나?)·로컬 '연구 기록' 스위치·조건 카드를 없앴다.
        // 남은 기록이 있으면 '기록 모두 지우기'만 보인다.
        v<View>(R.id.cardEffect).visibility = View.GONE
        v<View>(R.id.cardResearchToggle).visibility = View.GONE
        v<View>(R.id.researchBox).visibility = View.GONE
    }


    /**
     * 플레이스토어판(play) 첫 출시: 연구 참여 없음(회장 결정 2026-12-16, docs/PLAY_RELEASE.md).
     * 연구 카드는 개인정보처리방침 링크만 남기고, 설정의 '내 정보' 질문(연구 참여자 전용)도 숨긴다. github 판은 아래 renderStudy 그대로.
     */
    private fun renderStudyPlay() {
        val card = v<android.view.ViewGroup>(R.id.cardStudy)
        card.setBackgroundResource(R.drawable.bd_card_surface)
        for (i in 0 until card.childCount) card.getChildAt(i).visibility = View.GONE
        v<View>(R.id.btnStudyPrivacy).visibility = View.VISIBLE
        v<View>(R.id.btnProfile).visibility = View.GONE
        v<View>(R.id.txtProfile).visibility = View.GONE
        v<TextView>(R.id.txtPrivacyTag).apply {
            text = T.r("🔒 이 폰 안에서만", "🔒 On this phone only")
            contentDescription = T.r("이 폰 안에서만 배워요. 인터넷으로 보내지 않아요.", "Learns on this phone only. Nothing is sent over the internet.")
        }
    }

    private fun renderStudy(st: StudyInfo) {
        if (io.github.manaofacsha.ridedots.BuildConfig.PLAY) { renderStudyPlay(); return }
        val active = st.phase == "ACTIVE"
        // v0.14.0: 연구 참여 중이면 '이 폰 안에서만'은 사실이 아니다(탑승 요약을 보냄).
        v<TextView>(R.id.txtPrivacyTag).apply {
            text = if (active) T.r("📤 연구 참여 중", "📤 In the study") else T.r("🔒 이 폰 안에서만", "🔒 On this phone only")
            contentDescription = if (active) T.r("연구 참여 중. 탑승 요약 숫자를 익명으로 보내요.", "In the study. Ride summary numbers are sent anonymously.")
            else T.r("이 폰 안에서만 배워요. 인터넷으로 보내지 않아요.", "Learns on this phone only. Nothing is sent over the internet.")
        }
        val withdrawing = st.phase == "WITHDRAWING"
        v<TextView>(R.id.txtStudyStatus).text = when {
            active -> T.r("✓ 참여 중", "✓ Joined")
            withdrawing -> T.r("그만두고 지우는 중", "Leaving and deleting")
            else -> T.r("참여 안 함", "Not joined")
        }
        // 한 줄 요약 + 나머지(참여 번호·건강 정보·오류·주의)는 "자세히 ▸"
        v<TextView>(R.id.txtStudyLine).text = when {
            active -> T.r("보냄 ${st.sentRides}건", "Sent ${st.sentRides}") + (if (st.queued > 0) T.r(", 대기 ${st.queued}건", ", waiting ${st.queued}") else "") +
                (if (st.lastError != null) T.r(", ⚠ 다시 시도", ", ⚠ retrying") else "")
            withdrawing -> T.r("남은 작업 ${st.queued}건, 연결되면 자동으로 해요", "${st.queued} left, runs when online")
            else -> st.withdrawResult?.substringBefore('.')?.take(28) ?: T.r("요약 숫자만 보내요. 앱은 똑같아요", "Sends summary numbers only. The app stays the same")
        }
        v<TextView>(R.id.txtStudyDetail).text = when {
            active -> buildString {
                st.pid?.let { append(T.r("참여 번호 $it\n", "Participant ID $it\n")) }
                append(T.r("보낸 탑승 ${st.sentRides}건", "Rides sent: ${st.sentRides}"))
                if (st.queued > 0) append(T.r(", 보낼 예정 ${st.queued}건", ", waiting: ${st.queued}"))
                if (st.rejected > 0) append(T.r(", 서버가 거절 ${st.rejected}건", ", rejected by server: ${st.rejected}"))
                append(if (st.health) T.r("\n멀미 점수 포함(건강 정보에 동의함)", "\nSickness scores included (health data consent given)")
                else T.r("\n멀미 점수는 보내지 않아요(건강 정보에 동의하지 않음)", "\nSickness scores are not sent (no health data consent)"))
                st.lastError?.let { append(T.r("\n마지막 보내기: $it. 연결되면 자동으로 다시 보내요.", "\nLast send: $it. It retries automatically when online.")) }
                append(T.r("\n참여 번호는 비공개 창구로 기록 삭제나 열람을 요청할 때만 쓰세요(공개 게시판에는 쓰지 마세요). 앱을 지우기 전에 '그만두기'를 눌러 주세요.",
                    "\nUse your participant ID only when asking through the private channel to see or delete your data (never post it publicly). Tap 'Leave' before uninstalling the app."))
            }
            withdrawing -> T.r("이제 아무것도 보내지 않아요. 남은 삭제 작업 ${st.queued}건은 인터넷이 연결되면 자동으로 지워요.", "Nothing more will be sent. ${st.queued} deletion task(s) left, done automatically when online.") +
                (st.lastError?.let { "\n($it)" } ?: "")
            else -> (st.withdrawResult?.let { "$it\n\n" } ?: "") +
                T.r("동의한 분만 탑승이 끝날 때 요약 숫자(탑승 후 질문을 켰다면 그 답도)를 연구 서버(서울)로 보내요. 위치, 이름, 연락처, 기기 번호는 받지 않아요. 참여하지 않아도 앱은 똑같아요.",
                    "Only if you agree: when a ride ends, summary numbers (and your after-ride answers, if turned on) are sent to the study server in Seoul. No location, name, contact details or device ID. The app works the same if you don't join.")
        }
        v<View>(R.id.btnStudyJoin).visibility = if (st.phase == "NONE") View.VISIBLE else View.GONE
        v<View>(R.id.btnStudySent).visibility = if (active) View.VISIBLE else View.GONE
        v<View>(R.id.btnStudyProfile).visibility = if (active && st.canProfile) View.VISIBLE else View.GONE
        v<View>(R.id.btnStudyRetry).visibility = if ((active || withdrawing) && st.queued > 0) View.VISIBLE else View.GONE
        v<View>(R.id.swStudyWifi).visibility = if (active) View.VISIBLE else View.GONE
        // 설정 > 탑승 후 질문 > 내 정보(1회성, 선택, 언제든). 연구 참여에서 해당 항목에 동의했을 때만 쓸 수 있다.
        val canProfile = active && st.canProfile
        // 못 쓸 때는 버튼을 숨긴다(회색 비활성 버튼도 그림자가 있어 눌러 볼 것처럼 보이므로)
        v<View>(R.id.btnProfile).visibility = if (canProfile) View.VISIBLE else View.GONE
        v<TextView>(R.id.txtProfile).text = if (canProfile)
            T.r("나이대 등 한 번만 물어요. 안 해도 돼요", "Age range and more, asked once. Optional")
        else T.r("내 정보 질문은 연구에 참여할 때만 해요", "Profile questions are only for study participants")
        v<View>(R.id.btnStudyWithdraw).visibility = if (active) View.VISIBLE else View.GONE
        binding = true
        v<Switch>(R.id.swStudyWifi).isChecked = st.wifiOnly
        binding = false
    }

    private fun setSeek(seek: SeekBar, range: IntRange, value: Int) {
        seek.progress = (value - range.first).coerceIn(0, range.last - range.first)
    }

    private fun bindSeek(seekId: Int, labelId: Int, range: IntRange, label: (Int) -> String, save: (Int) -> Unit): SeekBar {
        val seek = v<SeekBar>(seekId)
        val text = v<TextView>(labelId)
        seek.max = range.last - range.first
        seek.keyProgressIncrement = 1
        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, p: Int, fromUser: Boolean) {
                val value = p + range.first
                text.text = label(value)
                if (Build.VERSION.SDK_INT >= 30) s.stateDescription = label(value)
                // 손·키보드·TalkBack 어느 쪽으로 바꿔도 저장하고 '지금 상황' 표시를 맞춘다.
                if (fromUser && !binding) { save(value); syncControls() }
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        text.text = label(seek.progress + range.first)
        return seek
    }

    companion object {
        val SHORT: Map<String, String> get() = mapOf(
            "default" to T.r("기본", "Default"), "video" to T.r("영상, 게임", "Video, games"), "reading" to T.r("글 읽기", "Reading"),
            "citybus" to T.r("시내버스", "City bus"), "highway" to T.r("고속도로", "Highway"), "sensitive" to T.r("멀미 심함", "Very sensitive"),
            "trainboat" to T.r("기차, 배", "Train, boat"),
        )
        /** 예보 신호등 3칸 이름 */
        fun meterNames() = listOf(T.r("괜찮음", "OK"), T.r("주의", "Caution"), T.r("곧 불편", "Sick soon"))
        /** 설정 > 앱 업데이트 ⓘ (v0.10.0 전에는 카드에 늘 보이던 문단) */
        val UPDATE_INTERNET_INFO: String get() = T.r(
            "인터넷은 두 곳에만 써요.\n① 업데이트 확인: GitHub의 RideDots 릴리스 주소. 자동 업데이트를 끄면 '새 버전 확인'을 직접 누를 때만 접속해요.\n② 연구 서버(Google Firebase, 서울): '연구 참여'에 동의했을 때만 동의한 탑승 요약을 보내고, 그만두면 지워요.\n참여하지 않으면 기록과 센서 값은 어디로도 보내지 않아요. 받은 파일은 지문(sha256)과 서명이 지금 앱과 같을 때만 설치해요.",
            "The internet is used in only two places.\n① Update check: the RideDots releases page on GitHub. With auto-update off, it connects only when you tap 'Check for updates'.\n② Study server (Google Firebase, Seoul): only if you agree to join the study, it sends the ride summaries you agreed to and deletes them when you leave.\nIf you don't join, records and sensor values are never sent anywhere. Downloaded files are installed only if their fingerprint (sha256) and signature match this app.")
        const val REPO_URL = "https://github.com/ManaOfAcsha/motion-cues"
        const val TAB_HOME = 0
        const val TAB_RECORDS = 1
        const val TAB_HELP = 2
        const val TAB_SETTINGS = 3
        const val UNDO_MS = 6_000L
    }
}
