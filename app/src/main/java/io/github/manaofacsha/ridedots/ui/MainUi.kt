package io.github.manaofacsha.ridedots.ui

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
)

/** 홈 '멀미 예보' 카드. level: -1 꺼짐(지난 기록 요약) · 0 맑음 · 1 주의 · 2 곧 불편 */
data class ForecastCard(
    val title: String = "멀미 예보",
    val body: String = "",
    val level: Int = -1,
    /** 타는 중이면 '속 불편해요'·'탈것 고치기' 버튼을 보인다 */
    val riding: Boolean = false,
    val onsetMarked: Boolean = false,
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
    UNDO_STOP,
}

class MainUi(
    val root: View,
    private val prefs: Prefs,
    private val onAction: (UiAction) -> Unit,
    private val onAutoUpdate: (Boolean) -> Unit = {},
    private val onWifiOnly: (Boolean) -> Unit = {},
    private val onStudyWifi: (Boolean) -> Unit = {},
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
    private val tabNames = listOf("홈", "내 기록", "도움말", "설정")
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
                    if (Build.VERSION.SDK_INT >= 30) info.stateDescription = if (host.isSelected) "선택됨" else null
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
        val all = Presets.ALL.map { it.id to (SHORT[it.id] ?: it.label) } + (Presets.CUSTOM to "직접 설정")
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
        v<Button>(R.id.btnNotice).setOnClickListener { noticeAction?.let(onAction) }
        click(R.id.btnUpdateBanner, UiAction.UPDATE_BANNER)
        click(R.id.btnHomeOnset, UiAction.HOME_ONSET)
        click(R.id.btnHomeCorrect, UiAction.CORRECT_CTX)

        // ---------- 설정 ----------
        seekSize = bindSeek(R.id.seekSize, R.id.labelSize, Presets.SIZE_RANGE, { "점 크기: ${it}dp (기본 ${Presets.DEFAULT.dotSizeDp})" }) { prefs.dotSizeDp = it }
        seekCount = bindSeek(R.id.seekCount, R.id.labelCount, Presets.COUNT_RANGE, { "점 개수(한 줄): $it (기본 ${Presets.DEFAULT.dotCount})" }) { prefs.dotCount = it }
        seekOpacity = bindSeek(R.id.seekOpacity, R.id.labelOpacity, Presets.OPACITY_RANGE, { "진하기: $it% (기본 ${Presets.DEFAULT.opacityPct}%)" }) { prefs.opacityPct = it }
        seekSens = bindSeek(R.id.seekSens, R.id.labelSens, Presets.SENS_RANGE, { "민감도: $it% (기본 ${Presets.DEFAULT.sensitivityPct}%)" }) { prefs.sensitivityPct = it }
        v<Switch>(R.id.swAutoHide).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.autoHide = c; syncControls(); onAction(UiAction.SETTINGS_CHANGED) }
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
        v<Switch>(R.id.swSystemDots).setOnCheckedChangeListener { _: CompoundButton, c: Boolean ->
            if (!binding) { prefs.systemDots = c; onAction(UiAction.SETTINGS_CHANGED); lastState?.let { render(it) } }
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

    fun selectTab(i: Int, announce: Boolean = true) {
        tab = i
        pages.forEachIndexed { k, p -> p.visibility = if (k == i) View.VISIBLE else View.GONE }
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
        v<Switch>(R.id.swDepth).isChecked = prefs.depthDots
        v<Switch>(R.id.swSystemDots).isChecked = prefs.systemDots
        v<android.widget.RadioGroup>(R.id.rgQuick).check(if (prefs.quickEvery == 1) R.id.rbQuickAll else R.id.rbQuick5)
        v<Switch>(R.id.swDetailSurvey).isChecked = prefs.detailSurvey
        v<Switch>(R.id.swAskAfter).isChecked = prefs.askAfterRide
        // 세부 옵션은 스위치를 켰을 때만 보인다(꺼짐 = 아무것도 묻지 않음)
        v<View>(R.id.boxAskOptions).visibility = if (prefs.askAfterRide) View.VISIBLE else View.GONE
        v<TextView>(R.id.txtAskAfter).text = if (prefs.askAfterRide)
            "탑승이 끝나면 아래 방식으로 물어요. 답하지 않아도 괜찮아요."
        else "기본은 꺼짐이에요. 꺼 두면 탑승이 끝나도 아무것도 묻지 않아요. 앱은 '속 불편해요' 버튼과 사용 패턴만으로도 예보를 배워요."
        v<Switch>(R.id.swTailor).isChecked = prefs.tailor
        val cur = prefs.currentPresetId()
        for ((id, rb) in presetButtons) {
            rb.isChecked = id == cur
            // '직접 설정' 칩은 값을 직접 바꿨을 때만 보인다(누르면 설정 탭으로).
            if (id == Presets.CUSTOM) rb.visibility = if (cur == Presets.CUSTOM) View.VISIBLE else View.GONE
        }
        val p = Presets.byId(cur)
        v<TextView>(R.id.txtPresetDesc).text = p?.let { "${it.label} · ${it.description}" } ?: "직접 고른 값을 쓰는 중이에요. 위에서 상황을 누르면 그 설정으로 바뀌어요."
        v<TextView>(R.id.txtSettingsPreset).text = "지금: ${p?.label ?: "직접 설정"}"
        v<TextView>(R.id.txtSettingsPresetDesc).text = p?.description ?: "홈의 '지금 상황'에서 고르면 그 설정으로 바뀌어요."
        binding = false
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
        // 켜진 동안: 상태 설명 + 게이지 + 예보 요약 한 줄(자세한 예보는 아래 예보 카드)
        val body = buildString {
            t.statusBody?.let { append(it) }
            if (i.running && s.gaugeLine != null) append("\n").append(s.gaugeLine)
            if (i.running && f.level >= 0) append("\n").append(f.title.substringBefore(" (").substringBefore("(")).append(" · 아래 예보 참고")
            if (i.running && s.fallback) append("\n간이 센서 모드: 이 폰은 센서가 부족해 정확도가 낮아요.")
        }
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
                ToggleAction.START -> "멀미 점 시작. ${t.sub}"
                ToggleAction.PERMISSION -> "권한을 켜고 멀미 점 시작"
                ToggleAction.STOP -> "켜져 있어요. 누르면 정지. 지금: ${t.statusTitle}"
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

        // 타는 중엔 소개 한 줄을 숨긴다. '예보만' 모드엔 점 설정 칩이 필요 없다.
        v<View>(R.id.txtTagline).visibility = if (i.running) View.GONE else View.VISIBLE
        val chipsVis = if (i.systemDots) View.GONE else View.VISIBLE
        v<View>(R.id.labelPresets).visibility = chipsVis
        v<View>(R.id.presetChips).visibility = chipsVis
        v<View>(R.id.txtPresetDesc).visibility = chipsVis

        // v0.8.0 멀미 예보 카드. v0.9.0: 꺼져 있으면 짧게(접기) — 켜진 뒤 실제 예보가 들어가는 자리.
        val fBg = when (f.level) { 2 -> R.drawable.bd_card_pink; 1 -> R.drawable.bd_card_yellow; 0 -> R.drawable.bd_card_lime; else -> R.drawable.bd_card_surface }
        val fInk = ctx.getColor(if (f.level >= 0) R.color.bd_on_accent else R.color.bd_ink)
        v<View>(R.id.cardForecast).setBackgroundResource(fBg)
        v<TextView>(R.id.txtForecastTitle).apply { text = f.title; setTextColor(fInk) }
        val fBody = if (i.running) f.body else "시작하면 여기에 1분마다 예보가 나와요. 운전 중에는 쓰지 마세요."
        v<TextView>(R.id.txtForecastBody).apply { text = fBody; setTextColor(fInk); visibility = if (fBody.isBlank()) View.GONE else View.VISIBLE }
        v<View>(R.id.rowRideButtons).visibility = if (f.riding && i.running) View.VISIBLE else View.GONE
        v<Button>(R.id.btnHomeOnset).text = if (f.onsetMarked) "호흡 도우미" else "속 불편해요"

        // 알림 카드
        val kind = HomeModel.notice(i)
        val card = v<View>(R.id.cardNotice)
        card.visibility = if (kind == null) View.GONE else View.VISIBLE
        // 토글 아래 안내 한 줄: 꺼져 있을 때만(켜진 동안엔 카드가 이미 '누르면 정지'라고 말한다)
        v<View>(R.id.txtToggleHint).visibility = if (i.running) View.GONE else View.VISIBLE
        noticeAction = null
        if (kind != null) {
            val n = noticeContent(kind, i)
            card.setBackgroundResource(n.bg)
            v<ImageView>(R.id.imgNotice).setImageResource(n.icon)
            v<TextView>(R.id.txtNoticeTitle).text = n.title
            v<TextView>(R.id.txtNoticeBody).text = n.body
            v<Button>(R.id.btnNotice).apply {
                visibility = if (n.button == null) View.GONE else View.VISIBLE
                text = n.button
                isEnabled = !(kind == NoticeKind.UPDATE_READY && s.installing)
            }
            noticeAction = n.action
        }

    }

    // ---------- v0.9.0 정지 되돌리기 ----------
    private val hideUndoRunnable = Runnable { hideUndo() }

    /** 홈 토글로 막 껐을 때 6초 동안 '다시 켜기'. 확인 창 없이 바로 끄되 실수는 한 번에 되돌린다. */
    fun showUndo(ms: Long = UNDO_MS) {
        val bar = v<View>(R.id.barUndo)
        v<TextView>(R.id.txtUndo).text = "멈췄어요. 실수였나요?"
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

    private fun renderAi(s: MainState) {
        v<TextView>(R.id.txtModelHeadline).text = s.modelHeadline
        v<TextView>(R.id.txtModelDetails).apply {
            text = s.modelDetails.joinToString("\n") { "• $it" }
            visibility = if (s.modelDetails.isEmpty()) View.GONE else View.VISIBLE
        }
        v<TextView>(R.id.txtTailorHeadline).text = s.tailorHeadline
        v<TextView>(R.id.txtTailorDetails).apply {
            text = s.tailorDetails.joinToString("\n") { "• $it" }
            visibility = if (s.tailorDetails.isEmpty()) View.GONE else View.VISIBLE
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

    private fun noticeContent(k: NoticeKind, i: HomeInputs): Notice = when (k) {
        NoticeKind.PROBLEM -> Notice(R.drawable.bd_card_pink, R.drawable.ic_st_warn,
            "지난번에 점이 멈췄어요", i.lastProblem ?: "",
            "진단 열기", UiAction.OPEN_DIAG)
        NoticeKind.NOTIF_OFF -> Notice(R.drawable.bd_card_yellow, R.drawable.ic_bell,
            "알림이 꺼져 있어요",
            "끌 때는 홈 맨 위 카드를 누르거나 빠른 설정 '멀미 점' 타일을 쓰세요.",
            "알림 설정 열기", UiAction.OPEN_NOTIF_SETTINGS)
        NoticeKind.BATTERY_OFF -> Notice(R.drawable.bd_card_pink, R.drawable.ic_battery,
            "백그라운드 실행이 꺼져 있어요",
            "다른 앱을 보는 동안 점이 굳을 수 있어요. 누르고 뜨는 창에서 '허용'만 누르면 돼요.",
            "백그라운드 실행 설정하기", UiAction.BATTERY)
        NoticeKind.SURVEY -> Notice(R.drawable.bd_card_sky, R.drawable.ic_survey,
            "지난 탑승 설문 ${i.pendingSurveys}건",
            "1분이면 돼요. 멀미 정도와 탈것만 골라 주세요.",
            "설문 남기기", UiAction.OPEN_SURVEY)
        NoticeKind.UPDATE_READY -> Notice(R.drawable.bd_card_lime, R.drawable.ic_update,
            "새 버전 ${i.updateReadyName} 준비됨",
            "누르면 설치해요. 설치하는 동안 앱이 잠깐 닫혔다 열려요.",
            "지금 설치", UiAction.INSTALL_UPDATE)
        NoticeKind.UPDATE_AFTER_RIDE -> Notice(R.drawable.bd_card_lime, R.drawable.ic_update,
            "새 버전 ${i.updateReadyName} 준비됨",
            "타는 중에는 설치하지 않아요. 내려서 '정지'한 뒤 설치할 수 있어요.",
            null, null)
    }

    private fun renderSettings(s: MainState) {
        // 백그라운드 실행 카드(맨 위): 상태 꼬리표 + 설정하기
        val bgOk = !s.home.batteryRestricted
        v<View>(R.id.cardBackground).setBackgroundResource(if (bgOk) R.drawable.bd_card_surface else R.drawable.bd_card_pink)
        v<TextView>(R.id.txtBgBadge).apply {
            text = if (bgOk) "✓ 허용됨" else "✕ 안 됨"
            setBackgroundResource(if (bgOk) R.drawable.bd_card_lime else R.drawable.bd_card_surface)
            setTextColor(ctx.getColor(if (bgOk) R.color.bd_on_accent else R.color.bd_ink))
            contentDescription = if (bgOk) "백그라운드 실행 허용됨" else "백그라운드 실행 안 됨"
        }
        val onCard = ctx.getColor(if (bgOk) R.color.bd_ink else R.color.bd_on_accent)
        v<TextView>(R.id.txtBgTitle).apply { setTextColor(onCard); compoundDrawableTintList = android.content.res.ColorStateList.valueOf(onCard) }
        v<TextView>(R.id.txtBgBody).apply {
            setTextColor(onCard)
            text = if (bgOk) "다른 앱을 보는 동안에도 점이 멈추지 않게 허용돼 있어요." +
                (if (s.samsung) "\n\n${SystemActions.SAMSUNG_STEPS}" else "")
            else "지금은 휴대폰이 RideDots 를 재울 수 있어 점이 굳을 수 있어요. '설정하기'를 누르고, 뜨는 창에서 '허용'을 누르세요." +
                (if (s.samsung) "\n\n${SystemActions.SAMSUNG_STEPS}" else "")
        }
        v<Button>(R.id.btnBgSetup).apply {
            text = if (bgOk) "배터리 설정 확인" else "설정하기"
            setBackgroundResource(if (bgOk) R.drawable.bd_btn_surface else R.drawable.bd_btn_yellow)
            setTextColor(ctx.getColorStateList(if (bgOk) R.color.bd_text_surface else R.color.bd_text_enabled))
        }
        v<View>(R.id.btnBgSamsung).visibility = if (s.samsung) View.VISIBLE else View.GONE

        binding = true
        v<TextView>(R.id.txtVersion).text = "지금 버전: ${s.versionName}"
        v<Switch>(R.id.swAutoUpdate).isChecked = s.autoUpdate
        v<Switch>(R.id.swWifiOnly).apply { isChecked = s.wifiOnly; isEnabled = s.autoUpdate }
        binding = false
        val ready = s.home.updateReadyName
        v<TextView>(R.id.txtUpdateStatus).apply {
            val changes = s.updateChanges.takeIf { it.isNotEmpty() && ready != null }?.joinToString("\n") { "• $it" }
            text = listOfNotNull(s.updateStatus.ifBlank { null }, changes?.let { "바뀐 점:\n$it" }).joinToString("\n")
            visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
        }
        v<Button>(R.id.btnUpdateInstall).apply {
            visibility = if (ready != null) View.VISIBLE else View.GONE
            text = if (ready != null) "지금 설치 ($ready)" else "지금 설치"
            isEnabled = !s.installing
        }
        v<View>(R.id.btnUpdateAllow).visibility =
            if (!s.canInstall && (ready != null || s.autoUpdate)) View.VISIBLE else View.GONE
    }

    private fun renderResearch(s: MainState) {
        val research = prefs.researchEnabled
        v<View>(R.id.cardEffect).setBackgroundResource(if (s.effectGood) R.drawable.bd_card_lime else R.drawable.bd_card_yellow)
        v<TextView>(R.id.txtEffectHeadline).text = s.effectHeadline.ifBlank {
            "아직 기록이 없어요. 아래 버튼으로 시작하면 탑승마다 점 켬/끔을 앱이 무작위로 정하고, '속 불편해요'·가끔 한 번 누르기·사용 패턴으로 비교해요(자세한 설문은 설정에서 켤 때만)."
        }
        v<TextView>(R.id.txtEffectDetails).apply {
            text = s.effectDetails.joinToString("\n") { "• $it" }
            visibility = if (s.effectDetails.isEmpty()) View.GONE else View.VISIBLE
        }
        v<View>(R.id.btnEffectStart).visibility = if (research) View.GONE else View.VISIBLE
        v<TextView>(R.id.txtPatternHeadline).text = s.patternHeadline
        v<TextView>(R.id.txtPatternDetails).apply {
            text = s.patternDetails.joinToString("\n") { "• $it" }
            visibility = if (s.patternDetails.isEmpty()) View.GONE else View.VISIBLE
        }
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
        val randomize = prefs.researchRandomize
        v<View>(R.id.rgCondition).visibility = if (randomize) View.GONE else View.VISIBLE
        v<TextView>(R.id.txtCondition).text = if (randomize) {
            "탑승마다 점 보이기/숨기기를 앱이 무작위로 정해요(길게 보면 반반). 시작할 때 알림에 이번 조건이 나와요. 조건을 보고 그만두지 말고 그대로 타 주세요."
        } else {
            "이번 탑승 조건을 직접 고르세요(탑승마다 번갈아). 무작위 배정이 더 공정해요."
        }
        v<TextView>(R.id.txtCount).text = "탑승 ${s.researchCount}건"
        v<TextView>(R.id.txtSummary).text =
            "점 보임 ${s.cuesShownRides} · 점 숨김 ${s.cuesHiddenRides} · 설문 완료 ${s.surveyedRides}" +
                if (pending > 0) "\n설문 기다리는 중 ${pending}건" else ""
        v<Button>(R.id.btnSurvey).apply {
            visibility = if (pending > 0) View.VISIBLE else View.GONE
            text = if (pending > 1) "지난 탑승 설문 남기기 (${pending}건)" else "지난 탑승 설문 남기기"
        }
        setBadge(TAB_RECORDS, pending > 0, "내 기록, 설문 ${pending}건 대기")
        setBadge(TAB_SETTINGS, s.home.updateReadyName != null, "설정, 새 버전 준비됨")
    }

    private fun renderStudy(st: StudyInfo) {
        val active = st.phase == "ACTIVE"
        val withdrawing = st.phase == "WITHDRAWING"
        v<TextView>(R.id.txtStudyStatus).text = when {
            active -> "참여 중" + (st.pid?.let { " · 참여 번호 $it" } ?: "")
            withdrawing -> "그만두는 중 · 서버 기록 지우는 중"
            else -> "참여하지 않음 (기본)"
        }
        v<TextView>(R.id.txtStudyDetail).text = when {
            active -> buildString {
                append("보낸 탑승 ${st.sentRides}건")
                if (st.queued > 0) append(" · 보낼 예정 ${st.queued}건")
                if (st.rejected > 0) append(" · 서버가 거절 ${st.rejected}건")
                append(if (st.health) "\n멀미 점수 포함(건강 정보 동의함)" else "\n멀미 점수는 보내지 않아요(건강 정보 동의 안 함)")
                st.lastError?.let { append("\n마지막 보내기: $it — 연결되면 자동으로 다시 보내요.") }
                append("\n참여 번호는 비공개 창구로 삭제·열람을 요청할 때만 쓰세요(공개 게시판엔 쓰지 마세요). 앱을 지우기 전에 '그만두기'를 눌러 주세요.")
            }
            withdrawing -> "이제 아무것도 보내지 않아요. 남은 지울 작업 ${st.queued}건 — 인터넷이 연결되면 자동으로 지워요." +
                (st.lastError?.let { "\n($it)" } ?: "")
            else -> (st.withdrawResult?.let { "$it\n\n" } ?: "") +
                "동의한 분만, 탑승이 끝날 때 요약 숫자(탑승 후 질문을 켰다면 그 답도)를 연구 서버(서울)로 보내요. 위치·이름·연락처·기기 번호는 받지 않아요. 참여하지 않아도 앱은 똑같아요."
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
            "나이대·평소 멀미 정도처럼 한 번만 묻는 질문이에요. 언제든 답하거나 고칠 수 있어요. 안 해도 돼요."
        else "연구 참여(내 기록 탭)에서 '나에 대한 정보'에 동의했을 때만 쓰여요. 안 해도 앱은 똑같아요."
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
        val SHORT = mapOf(
            "default" to "기본", "video" to "영상·게임", "reading" to "글 읽기", "citybus" to "시내버스",
            "highway" to "고속도로", "sensitive" to "멀미 심함", "trainboat" to "기차·배",
        )
        const val REPO_URL = "https://github.com/ManaOfAcsha/motion-cues"
        const val TAB_HOME = 0
        const val TAB_RECORDS = 1
        const val TAB_HELP = 2
        const val TAB_SETTINGS = 3
        const val UNDO_MS = 6_000L
    }
}
