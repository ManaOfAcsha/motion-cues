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
    STUDY_JOIN, STUDY_SENT, STUDY_PROFILE, STUDY_RETRY, STUDY_WITHDRAW, LINK_PRIVACY,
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
    private val tabs = listOf(R.id.navHome, R.id.navSettings, R.id.navResearch, R.id.navInfo).map { v<TextView>(it) }
    private val pages = listOf(R.id.tabHome, R.id.tabSettings, R.id.tabResearch, R.id.tabInfo).map { v<View>(it) }
    private val tabNames = listOf("홈", "설정", "효과", "정보")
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
        v<Button>(R.id.btnToggle).setOnClickListener { onAction(UiAction.TOGGLE) }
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
                if (id == Presets.CUSTOM) { selectTab(1); syncControls(); return@setOnClickListener }
                Presets.byId(id)?.let { prefs.applyPreset(it) }
                syncControls()
                onAction(UiAction.SETTINGS_CHANGED)
            }
        }
        v<Button>(R.id.btnNotice).setOnClickListener { noticeAction?.let(onAction) }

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
        v<TextView>(R.id.txtInfoVersion).text = "RideDots ${s.versionName}"
    }

    private fun renderHome(s: MainState, nowMs: Long) {
        val i = s.home
        v<TextView>(R.id.txtHomeVersion).text = "v${s.versionName}"
        val status = smoother.update(HomeModel.status(i), nowMs)
        val (bg, icon, title, body0) = when (status) {
            HomeStatus.NO_PERMISSION -> Quad(R.drawable.bd_card_pink, R.drawable.ic_st_lock, "권한이 필요해요", "'다른 앱 위에 표시'를 켜야 점이 보여요. 아래 버튼 → 목록에서 RideDots 켜기 → 뒤로 가기.")
            HomeStatus.OFF -> Quad(R.drawable.bd_card_surface, R.drawable.ic_st_off, "꺼져 있어요", "차에 타면 아래 '시작'을 누르세요.")
            HomeStatus.SENSOR_PROBLEM -> Quad(R.drawable.bd_card_pink, R.drawable.ic_st_warn, "센서 신호가 멈췄어요", "다시 켜는 중이에요. 오래가면 정보 탭의 진단을 열어 주세요.")
            HomeStatus.HIDDEN_COMPARISON -> Quad(R.drawable.bd_card_sky, R.drawable.ic_st_hidden, "기록 중 · 이번엔 점 숨김", "비교용 탑승이라 점이 안 보이는 게 정상이에요. 그대로 타 주세요.")
            HomeStatus.AUTO_HIDDEN -> Quad(R.drawable.bd_card_sky, R.drawable.ic_st_hidden, "켜짐 · 조용해서 숨김", "30초 넘게 흔들림이 없어 점을 숨겼어요. 움직이면 다시 보여요.")
            HomeStatus.RESTING -> Quad(R.drawable.bd_card_sky, R.drawable.ic_st_rest, "켜짐 · 쉬는 중", "정차·등속이라 점이 거의 안 움직여요. 정상이에요.")
            HomeStatus.MOVING -> Quad(R.drawable.bd_card_lime, R.drawable.ic_st_moving, "켜짐 · 움직임 따라가는 중", "다른 앱을 써도 화면 가장자리에 점이 보여요.")
        }
        val body = buildString {
            append(body0)
            if (i.running && s.gaugeLine != null) append("\n").append(s.gaugeLine)
            if (i.running && s.fallback) append("\n간이 센서 모드: 이 폰은 센서가 부족해 정확도가 낮아요.")
        }
        val onAccent = status != HomeStatus.OFF
        val ink = ctx.getColor(if (onAccent) R.color.bd_on_accent else R.color.bd_ink)
        v<View>(R.id.cardStatus).setBackgroundResource(bg)
        v<ImageView>(R.id.imgStatus).apply { setImageResource(icon); setColorFilter(ink) }
        val titleView = v<TextView>(R.id.txtStatusTitle)
        if (titleView.text.toString() != title) {
            // 작은 상태끼리 바뀔 때는 낭독하지 않는다(라이브 영역 폭주 방지).
            val prev = lastStatus
            titleView.accessibilityLiveRegion =
                if (prev != null && !prev.major && !status.major) View.ACCESSIBILITY_LIVE_REGION_NONE
                else View.ACCESSIBILITY_LIVE_REGION_POLITE
            titleView.text = title
        }
        lastStatus = status
        titleView.setTextColor(ink)
        v<TextView>(R.id.txtStatusBody).apply { text = body; setTextColor(ink) }

        // 알림 카드
        val kind = HomeModel.notice(i)
        val card = v<View>(R.id.cardNotice)
        card.visibility = if (kind == null) View.GONE else View.VISIBLE
        // 카드가 있을 때는 아래 안내 한 줄을 숨겨 주 버튼이 화면 안에 남게 한다.
        v<View>(R.id.txtToggleHint).visibility = if (kind == null) View.VISIBLE else View.GONE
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

        // 주 버튼: 꺼짐=노랑 '시작' / 켜짐=분홍 '정지' / 권한 없음=노랑 '권한 켜고 시작' (색·모양·글 3중 구분)
        v<Button>(R.id.btnToggle).apply {
            val (b, ic, t) = when {
                i.running -> Triple(R.drawable.bd_btn_pink, R.drawable.ic_stop, "정지")
                !i.hasOverlay -> Triple(R.drawable.bd_btn_yellow, R.drawable.ic_st_lock, "권한 켜고 시작")
                else -> Triple(R.drawable.bd_btn_yellow, R.drawable.ic_play, "시작")
            }
            setBackgroundResource(b)
            val d = ctx.getDrawable(ic)!!.mutate().apply { setTint(ctx.getColor(R.color.bd_on_accent)) }
            val sz = (34 * dp).toInt(); d.setBounds(0, 0, sz, sz)
            setCompoundDrawablesRelative(d, null, null, null)
            text = t
            contentDescription = if (i.running) "멀미 점 정지" else if (!i.hasOverlay) "권한을 켜고 멀미 점 시작" else "멀미 점 시작"
        }
    }

    private data class Quad(val a: Int, val b: Int, val c: String, val d: String)
    private data class Notice(val bg: Int, val icon: Int, val title: String, val body: String, val button: String?, val action: UiAction?)

    private fun noticeContent(k: NoticeKind, i: HomeInputs): Notice = when (k) {
        NoticeKind.PROBLEM -> Notice(R.drawable.bd_card_pink, R.drawable.ic_st_warn,
            "지난번에 점이 멈췄어요", i.lastProblem ?: "",
            "진단 열기", UiAction.OPEN_DIAG)
        NoticeKind.NOTIF_OFF -> Notice(R.drawable.bd_card_yellow, R.drawable.ic_bell,
            "알림이 꺼져 있어요",
            "끌 때는 이 화면의 '정지'나 빠른 설정 '멀미 점' 타일을 쓰세요." +
                if (i.research) " 탑승 후 설문은 연구 탭에서 남길 수 있어요." else "",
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
            "아직 기록이 없어요. 아래 버튼으로 시작하면 탑승마다 점 켬/끔을 앱이 무작위로 정하고, 내릴 때 멀미 정도를 물어요."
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
        tabs[2].text = if (pending > 0) "효과 ●" else "효과"
        tabs[2].contentDescription = if (pending > 0) "효과, 설문 ${pending}건 대기" else null
        tabs[1].text = if (s.home.updateReadyName != null) "설정 ●" else "설정"
        tabs[1].contentDescription = if (s.home.updateReadyName != null) "설정, 새 버전 준비됨" else null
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
                "동의한 분만, 탑승이 끝날 때 요약 숫자와 설문 답을 연구 서버(서울)로 보내요. 위치·이름·연락처·기기 번호는 받지 않아요. 참여하지 않아도 앱은 똑같아요."
        }
        v<View>(R.id.btnStudyJoin).visibility = if (st.phase == "NONE") View.VISIBLE else View.GONE
        v<View>(R.id.btnStudySent).visibility = if (active) View.VISIBLE else View.GONE
        v<View>(R.id.btnStudyProfile).visibility = if (active && st.canProfile) View.VISIBLE else View.GONE
        v<View>(R.id.btnStudyRetry).visibility = if ((active || withdrawing) && st.queued > 0) View.VISIBLE else View.GONE
        v<View>(R.id.swStudyWifi).visibility = if (active) View.VISIBLE else View.GONE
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
    }
}
