package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.effect.EffectReport
import io.github.manaofacsha.ridedots.settings.Presets
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.ConsentText
import io.github.manaofacsha.ridedots.research.CsvProvider
import io.github.manaofacsha.ridedots.research.RideRecorder
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.ResearchStore
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.service.CueDiagnostics
import io.github.manaofacsha.ridedots.service.CueService
import io.github.manaofacsha.ridedots.service.CrashKeeper
import io.github.manaofacsha.ridedots.update.UpdateInstaller
import io.github.manaofacsha.ridedots.update.Updater

/**
 * v0.3.0: 한 화면 스크롤 → 하단 탭 4개(홈·설정·연구·정보). 설계는 docs/UX.md.
 * 여기서는 서비스·업데이트·연구 기록에서 값을 모아 [MainUi] 에 넘기고, 버튼 동작을 실제 기능에 잇는다.
 * 센서·연구·업데이트 로직 자체는 바꾸지 않았다.
 */
class MainActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var log: SessionLog
    private lateinit var ui: MainUi
    private val refresh: () -> Unit = { render() }
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            render()
            if (CueService.running) handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashKeeper.install(this)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        prefs.migrate()
        log = SessionLog(this)
        // v0.12.0 폴더블·큰 화면: 창 크기에 맞춰 탭 위치·두 칸·내용 폭을 바꾼다(펼치기·접기마다 다시 만들어짐).
        layoutSpec = Adaptive.current(this)
        val dual = Adaptive.applyMain(findViewById(R.id.mainRoot), layoutSpec)
        ui = MainUi(
            dualPane = dual,
            root = findViewById(R.id.mainRoot),
            prefs = prefs,
            onAction = ::onAction,
            onAutoUpdate = { Updater.setAuto(this, it); render() },
            onWifiOnly = { Updater.setWifiOnly(this, it) },
            onStudyWifi = { Research.setWifiOnly(this, it) },
        )
        // 2026-12-16 플레이 판 targetSdk 36: 안드로이드 16 은 onBackPressed 를 부르지 않는다(예측형 뒤로 가기 기본 켜짐).
        // 같은 동작(다른 탭이면 홈으로, 점이 켜져 있으면 안내 후 뒤로)을 뒤로 가기 콜백으로 잇는다. 옵트인이 아닌 기기(안드로이드 13~15)는
        // 콜백을 무시하고 아래 onBackPressed 를 그대로 쓴다. github 판(targetSdk 34)은 손대지 않는다.
        if (BuildConfig.PLAY && Build.VERSION.SDK_INT >= 33) {
            onBackInvokedDispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT) { handleBack(fromCallback = true) }
        }
        // 탭은 회전·프로세스 재생성 때만 복원. 런처·알림으로 새로 열면 늘 홈(빠른 끄기).
        savedInstanceState?.getInt(K_TAB)?.let { ui.selectTab(it, announce = false) }
        if (savedInstanceState == null && !prefs.onboardingDone) {
            startActivity(Intent(this, OnboardingActivity::class.java))
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        ui.selectTab(0, announce = false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(K_TAB, ui.tab)
    }

    // v0.12.0 폴더블: 접히는 선·자세(펼침/반쯤 접힘)를 받아, 배치 방식이 바뀌면 화면을 다시 만든다.
    private lateinit var layoutSpec: Adaptive.Spec
    private val windowInfo by lazy {
        androidx.window.java.layout.WindowInfoTrackerCallbackAdapter(androidx.window.layout.WindowInfoTracker.getOrCreate(this))
    }
    private val onWindowLayout = androidx.core.util.Consumer<androidx.window.layout.WindowLayoutInfo> { info ->
        val f = info.displayFeatures.filterIsInstance<androidx.window.layout.FoldingFeature>().firstOrNull()
        val h = f?.let {
            Adaptive.Hinge(
                vertical = it.orientation == androidx.window.layout.FoldingFeature.Orientation.VERTICAL,
                halfOpened = it.state == androidx.window.layout.FoldingFeature.State.HALF_OPENED,
                left = it.bounds.left, top = it.bounds.top, right = it.bounds.right, bottom = it.bounds.bottom,
            )
        }
        val c = resources.configuration
        Adaptive.lastHinge = Triple(c.screenWidthDp, c.screenHeightDp, h)
        val next = Adaptive.spec(c.screenWidthDp, c.screenHeightDp, h)
        android.util.Log.i("RideDotsFold", "창 ${c.screenWidthDp}x${c.screenHeightDp}dp 접히는 선=$h → ${next.mode} (지금 ${layoutSpec.mode})")
        if (next.mode != layoutSpec.mode || (next.hinge != null && next.hinge != layoutSpec.hinge)) recreate()
    }

    override fun onStart() {
        super.onStart()
        runCatching { windowInfo.addWindowLayoutInfoListener(this, mainExecutor, onWindowLayout) }
        CueService.seeThroughListener = onSeeThrough
        onSeeThrough(CueService.seeThroughLevel, CueService.seeThroughActive)
        xrPassthrough?.onStart()
        // XR: 세션은 늘 만든다(앱 창 크기·위치를 읽어 점 띠가 피하게 — 점 위치는 XR 에서 자동). 통과 화면은 '자동 투명화'를 켰을 때만 건드린다.
        xrPassthrough?.prepare()
    }

    override fun onStop() {
        runCatching { windowInfo.removeWindowLayoutInfoListener(onWindowLayout) }
        if (CueService.seeThroughListener === onSeeThrough) CueService.seeThroughListener = null
        applySeeThrough(0f)
        xrPassthrough?.onStop()
        super.onStop()
    }

    // ---- 2026-12-17 자동 투명화(실험, 기본 꺼짐): 급한 커브·급제동 동안 이 앱 창을 옅게 해 바깥을 보게 한다(L1: 우리 앱 창만) ----
    private var seeThroughApplied = 0f
    private val onSeeThrough: (Float, Boolean) -> Unit = { level, _ -> applySeeThrough(level) }

    private fun applySeeThrough(level: Float) {
        if (kotlin.math.abs(level - seeThroughApplied) < 0.02f && !(level == 0f && seeThroughApplied != 0f)) return
        seeThroughApplied = level
        val a = 1f - level * (1f - SEE_THROUGH_MIN_ALPHA)
        // 창 전체 불투명도(XR 에서는 공중의 앱 창 자체가 옅어진다) + 내용 뷰(창 불투명도를 무시하는 기기 대비).
        runCatching { window.attributes = window.attributes.also { it.alpha = a } }
        window.decorView.alpha = a
        io.github.manaofacsha.ridedots.ui.SeeThroughHooks.onLevel?.invoke(this, level)
        // L2(XR 만): 통과 화면(바깥 실제 풍경) 불투명도도 같이 올린다. 폰에서는 xrPassthrough 가 null.
        if (prefs.seeThrough) xrPassthrough?.onLevel(level)
    }

    /** XR 기기에서만 만든다(폰은 null — 세션·라이브러리 호출 없음). */
    private val xrPassthrough: XrPassthrough? by lazy {
        if (Xr.isXr(this)) XrPassthrough(this).also { it.requestFullSpace = prefs.sp.getBoolean(Prefs.K_XR_FULLSPACE, false) } else null
    }

    override fun onResume() {
        super.onResume()
        visible = true
        if (!CueService.running) CueService.recoverOpenSession(this)
        refreshHeavy(force = true)
        CueService.listeners += refresh
        Updater.listeners += refresh
        Research.listeners += refresh
        Research.syncSoon(this)
        if (BuildConfig.SELF_UPDATE) Updater.schedule(this)
        Updater.cleanupOld(this)
        if (BuildConfig.SELF_UPDATE) Updater.checkAsync(this, Updater.Trigger.APP_OPEN)
        ui.syncControls()
        render()
        xrPassthrough?.onResume()
    }

    override fun onDestroy() {
        xrPassthrough?.onDestroy()
        super.onDestroy()
    }

    override fun onPause() {
        xrPassthrough?.onPause()
        visible = false
        handler.removeCallbacks(tick)
        CueService.listeners -= refresh
        Updater.listeners -= refresh
        Research.listeners -= refresh
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() = handleBack(fromCallback = false)

    private fun handleBack(fromCallback: Boolean) {
        if (ui.tab != 0) { ui.selectTab(0); return }
        if (CueService.running) Toast.makeText(this, T.r("점은 계속 켜져 있어요. 알림에서 정지할 수 있어요", "Dots stay on. Stop them from the notification"), Toast.LENGTH_SHORT).show()
        // 콜백 경로: 시스템 기본(안드로이드 12+ 런처 첫 화면은 끝내지 않고 뒤로 보냄)과 같게 작업을 뒤로 보낸다.
        if (fromCallback) moveTaskToBack(true) else @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun collect(): MainState {
        val d = CueDiagnostics
        val running = CueService.running
        val ready = Updater.ready(this)
        // v0.15.0: 기록 파일은 매초 메인 스레드에서 읽지 않고, 백그라운드에서 30초마다(또는 화면에 돌아올 때) 읽어 둔 값을 쓴다.
        refreshHeavy()
        val h = heavy ?: Heavy()
        val doseRides = h.doseRides
        val pattern = h.pattern
        val ai = io.github.manaofacsha.ridedots.ai.Ai.latest(this) { if (visible) render() }
        val notifBlocked = Build.VERSION.SDK_INT >= 33 && prefs.notifRequested && !SystemActions.notifGranted(this)
        return MainState(
            home = HomeInputs(
                hasOverlay = SystemActions.hasOverlay(this),
                running = running,
                research = prefs.researchEnabled,
                showCues = CueService.currentShowCues,
                sensorStalled = running && d.stalledNow,
                screenOn = d.screenOn,
                active = d.active,
                resting = d.resting,
                lastProblem = CueService.lastProblem,
                notifBlocked = notifBlocked,
                batteryRestricted = !SystemActions.ignoringBattery(this),
                // v0.9.0: '탑승 후 짧은 질문 받기'가 꺼져 있으면 설문을 조르지 않는다(홈 카드·탭 배지 없음)
                pendingSurveys = if (prefs.askAfterRide) prefs.pendingSurveyIds.size else 0,
                updateReadyName = ready?.name,
                systemDots = prefs.systemDots,
            ),
            fallback = CueService.fallbackMode,
            versionName = BuildConfig.VERSION_NAME,
            researchCount = h.rows,
            cuesShownRides = h.shown,
            cuesHiddenRides = 0,
            surveyedRides = h.surveyed,
            // v0.14.0 점 켬/끔 비교를 없애서 효과 판정은 계산하지 않는다(카드도 숨김).
            effectHeadline = "",
            effectDetails = emptyList(),
            // 레드팀(연구통계): 초록 강조는 '증명됨'처럼 읽힌다 → 결과와 상관없이 같은 노랑 카드.
            gaugeLine = if (running) CueService.gaugeLine else null,
            patternHeadline = io.github.manaofacsha.ridedots.dose.OnsetModel.headline(pattern),
            patternDetails = if (pattern.ridesUsed == 0) emptyList() else io.github.manaofacsha.ridedots.dose.OnsetModel.details(pattern),
            patternHasData = doseRides.isNotEmpty(),
            autoUpdate = Updater.isAuto(this),
            wifiOnly = Updater.isWifiOnly(this),
            updateStatus = Updater.status(this),
            updateChanges = ready?.changes.orEmpty(),
            canInstall = UpdateInstaller.canInstall(this),
            installing = UpdateInstaller.installing,
            samsung = SystemActions.isSamsung(),
            study = studyInfo(),
            forecast = AiText.forecastCard(running, CueService.forecastNow, CueService.remedyNow, ai, CueService.currentContext,
                CueService.onsetMarked), // v0.15.0 글자 비교 대신 상태 값(영어에서 어긋나지 않게)),
            modelHeadline = AiText.modelHeadline(ai),
            modelDetails = AiText.modelDetails(ai),
            tailorHeadline = io.github.manaofacsha.ridedots.ai.Bandit.headline(ai.bandit, io.github.manaofacsha.ridedots.ai.Ai.tailorPause(prefs)),
            tailorDetails = if (ai.bandit.total < 1.0) emptyList() else io.github.manaofacsha.ridedots.ai.Bandit.details(ai.bandit),
            aiHasData = ai.rides.isNotEmpty(),
            // v0.10.0 막대 그림용 원자료
            ai = ai,
            tailorPaused = io.github.manaofacsha.ridedots.ai.Ai.tailorPause(prefs),
            pattern = pattern,
            effect = null,
        )
    }

    private data class Heavy(
        val rows: Int = 0, val shown: Int = 0, val surveyed: Int = 0,
        val doseRides: List<io.github.manaofacsha.ridedots.dose.OnsetModel.Ride> = emptyList(),
        val pattern: io.github.manaofacsha.ridedots.dose.OnsetModel.Profile = io.github.manaofacsha.ridedots.dose.OnsetModel.profile(emptyList()),
    )
    @Volatile private var heavy: Heavy? = null
    private var heavyAtMs = 0L
    private var heavyLoading = false

    private fun refreshHeavy(force: Boolean = false) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (heavyLoading || (!force && heavy != null && now - heavyAtMs < 30_000L)) return
        heavyLoading = true
        val app = applicationContext
        Thread {
            val h = runCatching {
                val rows = SessionLog(app).readRows()
                val dose = io.github.manaofacsha.ridedots.dose.DoseHistory(app).read()
                Heavy(rows.size, rows.count { it["condition"] == "cues_on" }, rows.count { !it["misc_max"].isNullOrBlank() },
                    dose, io.github.manaofacsha.ridedots.dose.OnsetModel.profile(dose))
            }.getOrNull()
            handler.post {
                heavyLoading = false
                if (h != null) { heavy = h; heavyAtMs = android.os.SystemClock.elapsedRealtime(); if (visible) render() }
            }
        }.start()
    }

    private fun studyInfo(): StudyInfo {
        val s = Research.state(this)
        return StudyInfo(
            phase = s.phase.name,
            pid = s.uid?.take(8),
            sentRides = s.sent.count { it.kind == "ride" },
            queued = s.pending.size,
            rejected = s.rejected,
            lastError = s.lastError,
            withdrawResult = s.withdrawResult,
            wifiOnly = s.wifiOnly,
            canProfile = s.consent?.let { it.profile || it.health } ?: false,
            health = s.consent?.health ?: false,
        )
    }

    private fun render() {
        ui.render(collect())
        handler.removeCallbacks(tick)
        if (CueService.running && visible) handler.postDelayed(tick, 1000)
    }

    private fun onAction(a: UiAction) {
        // 플레이스토어판 첫 출시: 연구 참여 동작은 화면에서 숨겼고, 혹시 불려도 아무것도 하지 않는다(연구 화면은 play 매니페스트에서 뺐다).
        if (BuildConfig.PLAY && a in PLAY_NO_STUDY) return
        when (a) {
            UiAction.TOGGLE -> toggle()
            UiAction.OPEN_OVERLAY -> SystemActions.openOverlay(this)
            UiAction.OPEN_DIAG -> startActivity(Intent(this, DiagnosticsActivity::class.java))
            UiAction.OPEN_NOTIF_SETTINGS -> SystemActions.openNotifSettings(this)
            UiAction.OPEN_SURVEY -> startActivity(Intent(this, SurveyActivity::class.java))
            UiAction.INSTALL_UPDATE -> installNow()
            UiAction.ALLOW_UNKNOWN -> runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) }
            UiAction.CHECK_UPDATE -> if (BuildConfig.SELF_UPDATE) Updater.checkAsync(this, Updater.Trigger.MANUAL)
            UiAction.RESEARCH_ON_REQUEST -> confirmResearch()
            UiAction.EXPORT -> export()
            UiAction.CLEAR -> confirmClear()
            UiAction.RIDE_SHARE -> shareRide()
            UiAction.RIDE_DELETE -> BdDialog.show(this, DLG_RIDE_DELETE, onPositive = {
                RideRecorder.deleteAll(java.io.File(filesDir, RideRecorder.DIR), CueService.recordingFile); render()
            })
            UiAction.CLEAR_PATTERN -> BdDialog.show(this, DLG_CLEAR_PATTERN, onPositive = {
                io.github.manaofacsha.ridedots.dose.DoseHistory(this).clear(); refreshHeavy(force = true); render()
            })
            UiAction.ADD_TILE -> SystemActions.requestAddTile(this) { ok ->
                if (!ok) BdDialog.show(this, DLG_TILE)
                else Toast.makeText(this, T.r("타일이 이미 있어요", "The tile is already added"), Toast.LENGTH_SHORT).show()
            }
            UiAction.BATTERY -> SystemActions.requestIgnoreBattery(this)
            UiAction.BATTERY_SAMSUNG -> SystemActions.openSamsungBattery(this)
            UiAction.ONBOARDING -> startActivity(Intent(this, OnboardingActivity::class.java))
            UiAction.LINK_SOURCE -> SystemActions.openUrl(this, MainUi.REPO_URL)
            UiAction.LINK_EFFICACY -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/EFFICACY.md")
            UiAction.OPEN_BREATH -> startActivity(Intent(this, BreathActivity::class.java))
            UiAction.LINK_RESEARCH -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/RESEARCH.md")
            UiAction.LINK_PROTOCOL -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/STUDY_PROTOCOL.md")
            UiAction.LINK_RELEASES -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/releases")
            // v0.14.0 확인 창 한 번으로 참여(4단계 동의 화면 대신). 멀미 점수·내 정보는 보내지 않는다(Research.quickJoin).
            UiAction.STUDY_JOIN -> BdDialog.show(this, BdDialog.Spec(T.r("연구에 참여할까요?", "Join the study?"),
                OnboardingContent.STUDY_BODY + T.r("\n\n만 19세 이상이고 한국에 사는 분만 참여할 수 있어요.", "\n\nOnly people aged 19 or older who live in Korea can join."),
                T.r("참여할게요", "Join"), T.r("안 할래요", "Not now")), onPositive = {
                    val ok = Research.quickJoin(this)
                    Toast.makeText(this, if (ok) T.r("참여했어요", "You joined the study") else T.r("참여를 시작하지 못했어요", "Couldn't join the study"), Toast.LENGTH_SHORT).show()
                    render()
                })
            UiAction.STUDY_SENT -> startActivity(Intent(this, SentDataActivity::class.java))
            UiAction.STUDY_PROFILE -> startActivity(Intent(this, ProfileActivity::class.java))
            UiAction.STUDY_RETRY -> { Research.syncSoon(this); Toast.makeText(this, T.r("보내는 중이에요", "Sending"), Toast.LENGTH_SHORT).show() }
            UiAction.STUDY_WITHDRAW -> BdDialog.show(this, DLG_WITHDRAW, onPositive = {
                Research.withdraw(this)
                render()
                Toast.makeText(this, T.r("그만뒀어요. 이제 보내지 않아요", "You left the study. Nothing more will be sent"), Toast.LENGTH_LONG).show()
            })
            UiAction.LINK_PRIVACY -> SystemActions.openUrl(this, ConsentText.PRIVACY_URL)
            UiAction.SETTINGS_CHANGED -> {}
            UiAction.HOME_ONSET -> startActivity(Intent(this, BreathActivity::class.java)
                .putExtra(BreathActivity.EXTRA_ONSET, !CueService.onsetMarked))
            UiAction.CORRECT_CTX -> BdDialog.choose(this, T.r("지금 무엇을 타고 있나요?", "What are you riding now?"),
                listOf(T.r("차나 버스", "Car or bus"), T.r("기차나 전철", "Train or subway"), T.r("배", "Boat"))) { k ->
                val c = listOf(io.github.manaofacsha.ridedots.context.Ctx.ROAD, io.github.manaofacsha.ridedots.context.Ctx.RAIL, io.github.manaofacsha.ridedots.context.Ctx.BOAT)[k]
                CueService.correctContext(this, c)
                Toast.makeText(this, T.r("고쳤어요: ${c.label}", "Updated: ${c.label}"), Toast.LENGTH_LONG).show()
            }
            UiAction.UPDATE_BANNER -> if (ui.bannerInstall) installNow() else {
                Toast.makeText(this, T.r("내린 뒤 '정지'를 누르고 설치해요", "After your ride, tap 'Stop' and then install"), Toast.LENGTH_LONG).show()
            }
            UiAction.AI_CLEAR -> BdDialog.show(this, DLG_CLEAR_AI, onPositive = {
                io.github.manaofacsha.ridedots.ai.Ai.clear(this)
                io.github.manaofacsha.ridedots.context.PersonalContextStore(java.io.File(filesDir, io.github.manaofacsha.ridedots.context.PersonalContextStore.FILE_NAME)).clear()
                render()
            })
            UiAction.LINK_AI -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/AI.md")
            UiAction.TAB_CHANGED -> render()
            UiAction.UNDO_STOP -> { ui.hideUndo(); if (!CueService.running) toggle() }
        }
    }

    private fun installNow() {
        val r = Updater.ready(this) ?: return
        if (!UpdateInstaller.canInstall(this)) {
            BdDialog.show(this, DLG_UNKNOWN_SOURCES,
                onPositive = { runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) } })
            return
        }
        if (CueService.running) {
            BdDialog.show(this, DLG_STOP_INSTALL, onPositive = {
                CueService.stop(this)
                window.decorView.postDelayed({ UpdateInstaller.install(this, r) }, 1500)
            })
            return
        }
        UpdateInstaller.install(this, r)
    }

    private fun toggle() {
        if (CueService.running) {
            // v0.9.0: 확인 창 없이 바로 끄고, 6초 동안 '다시 켜기'로 되돌릴 수 있게(docs/UX.md)
            CueService.stop(this)
            ui.showUndo()
            return
        }
        ui.hideUndo()
        if (!prefs.systemDots && !SystemActions.hasOverlay(this)) {
            SystemActions.openOverlay(this)
            return
        }
        // 온보딩을 건너뛴 사람만: 처음 시작할 때 한 번, 이유와 함께 알림 권한을 묻는다.
        if (Build.VERSION.SDK_INT >= 33 && !prefs.notifRequested && !SystemActions.notifGranted(this)) {
            prefs.notifRequested = true
            BdDialog.show(this, BdDialog.Spec(T.r("알림 허용", "Allow notifications"),
                T.r("알림에서 바로 '정지'할 수 있어요.\n허용하지 않아도 앱이나 타일로 끌 수 있어요.", "You can tap 'Stop' right from the notification.\nWithout it, you can still stop from the app or the tile."),
                T.r("계속", "Continue")),
                onPositive = { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF) },
                onDismiss = { CueService.start(this) })
            return
        }
        CueService.start(this)
    }

    private fun confirmResearch() {
        BdDialog.show(this, DLG_RESEARCH,
            onPositive = { prefs.researchEnabled = true; render() },
            onNegative = { ui.setResearchSwitch(false) })
    }

    private fun confirmClear() {
        BdDialog.show(this, DLG_CLEAR, onPositive = {
            log.clear(); prefs.pendingSurveyIds = emptyList(); prefs.openSessionRow = null; prefs.resetSchedule(); refreshHeavy(force = true); render()
        })
    }

    /** v0.17.0 가장 최근에 끝난 주행 기록 한 개를 공유 시트로(읽기 전용·일시 권한, 사용자가 고른 앱에만). */
    private fun shareRide() {
        val f = RideRecorder.list(java.io.File(filesDir, RideRecorder.DIR)).firstOrNull { it.name != CueService.recordingFile } ?: return
        val uri = CsvProvider.rideUri(packageName, f.name)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "RideDots ${f.name}")
            clipData = ClipData.newRawUri("RideDots", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, T.r("주행 기록 공유", "Share ride recording")))
    }

    private fun export() {
        if (log.count() == 0) {
            BdDialog.show(this, DLG_NO_RECORDS)
            return
        }
        val uri = CsvProvider.uri(packageName)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, T.r("RideDots 연구 기록", "RideDots study records"))
            clipData = ClipData.newRawUri("RideDots", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, T.r("기록 내보내기", "Export records")))
    }

    companion object {
        /** 자동 투명화 때 앱 창의 최소 불투명도(완전히 사라지면 앱이 꺼진 줄 안다) [추정] */
        const val SEE_THROUGH_MIN_ALPHA = 0.15f
        private val PLAY_NO_STUDY = setOf(UiAction.STUDY_JOIN, UiAction.STUDY_SENT, UiAction.STUDY_PROFILE, UiAction.STUDY_RETRY, UiAction.STUDY_WITHDRAW)
        private const val REQ_NOTIF = 1

        // 확인 창 글(화면 캡처 테스트도 같은 글을 쓴다)
        // v0.10.0 글 줄이기: 제목 짧게 · 본문 1~2줄 · 버튼은 동사. 긴 목록·근거는 details(자세히 ▸)로 접는다(지우지 않음).
        // v0.15.0 다국어: 언어를 바꾸면 바로 반영되게 getter 로 둔다(T.r 은 부를 때마다 언어를 본다).
        val DLG_UNKNOWN_SOURCES get() = BdDialog.Spec(T.r("설치 허용이 필요해요", "Allow installs"),
            T.r("1. '설정 열기' 누르기\n2. '이 출처 허용' 켜기\n3. 돌아와서 다시 설치", "1. Tap 'Open settings'\n2. Turn on 'Allow from this source'\n3. Come back and install again"),
            T.r("설정 열기", "Open settings"), T.r("나중에", "Later"),
            details = T.r("한 번만 켜 두면 안드로이드 12 이상에서는 다음부터 대부분 확인 창 없이 자동으로 업데이트돼요.",
                "Turn it on once. On Android 12 and later, most future updates then install automatically without asking."))
        val DLG_STOP_INSTALL get() = BdDialog.Spec(T.r("끄고 설치할까요?", "Stop and install?"),
            T.r("앱이 잠깐 닫혔다 열려요.", "The app will close and reopen briefly."), T.r("설치", "Install"), T.r("나중에", "Later"))
        val DLG_RESEARCH get() = BdDialog.Spec(T.r("기록 켜기", "Turn on records"),
            T.r("탑승 요약을 이 폰에만 저장해요.\n인터넷으로 보내지 않아요.", "Ride summaries are saved on this phone only.\nNothing is sent over the internet."),
            T.r("켜기", "Turn on"), T.r("취소", "Cancel"),
            details = T.r("저장하는 것:\n" +
                "• 시작 시각과 끝 시각, 사용 시간, 화면이 꺼져 있던 시간\n• 흔들림 크기 요약(평균, 상위 5%, 최대, 움직인 비율)과 점이 보인 비율\n" +
                "• 센서 종류, 샘플 수, 센서가 멈춘 횟수, 앱 버전\n" +
                "• 점 설정값과 상황별 설정 이름, 이번 탑승 조건(점 보이기 또는 숨기기)\n" +
                "• 탑승이 끝날 때 가끔 누른 한 번(😀 😐 🤢), 설문을 켰다면 설문 답(멀미 정도 0~10, 탈것 종류, 화면으로 한 일)\n" +
                "• 설문 없이 쓰는 지표: 화면을 끊지 않고 본 가장 긴 시간, 타는 중에 껐는지, 약한 신호(화면을 끄고 한동안 안 봄 등)\n\n" +
                "멀미 정도는 건강과 관련된 정보예요. 위치, 이름, 연락처, 기기 번호는 저장하지 않고, 이 기록은 인터넷으로 보내지 않아요('연구 참여'를 따로 켜고 동의했을 때만 요약을 보내요). " +
                "'기록 내보내기'를 직접 눌러야만 파일이 밖으로 나가고, 언제든 '기록 모두 지우기'로 지울 수 있어요. " +
                "속이 안 좋으면 언제든 실험을 멈추세요.",
                "What is saved:\n" +
                "• Start and end time, time used, time the screen was off\n• A summary of motion size (average, top 5%, maximum, share of time moving) and how often dots were visible\n" +
                "• Sensor type, sample count, sensor stall count, app version\n" +
                "• Dot settings and preset name, this ride's condition (dots shown or hidden)\n" +
                "• The single tap you sometimes give at the end of a ride (😀 😐 🤢) and, if surveys are on, your answers (sickness 0 to 10, vehicle type, what you did on screen)\n" +
                "• Measures that need no survey: longest unbroken screen time, whether you turned it off mid-ride, weak signals (such as turning the screen off for a while)\n\n" +
                "Sickness ratings are health-related information. Location, name, contact details and device IDs are not saved, and these records are not sent over the internet (summaries are sent only if you separately turn on 'Join the study' and agree). " +
                "Files leave the phone only when you tap 'Export records', and you can delete everything at any time with 'Delete all records'. " +
                "If you feel unwell, stop the experiment at any time."))
        val DLG_RIDE_DELETE get() = BdDialog.Spec(T.r("주행 기록을 모두 지울까요?", "Delete all ride recordings?"),
            T.r("이 폰에 저장된 센서 기록 파일이 지워져요. 되돌릴 수 없어요.", "The sensor log files on this phone will be deleted. This can't be undone."), T.r("지우기", "Delete"), T.r("취소", "Cancel"), danger = true)
        val DLG_CLEAR get() = BdDialog.Spec(T.r("기록을 지울까요?", "Delete records?"),
            T.r("되돌릴 수 없어요.", "This can't be undone."), T.r("지우기", "Delete"), T.r("취소", "Cancel"), danger = true)
        val DLG_CLEAR_PATTERN get() = BdDialog.Spec(T.r("패턴을 지울까요?", "Delete your pattern?"),
            T.r("미리 알림은 다시 3번 기록할 때까지 멈춰요.\n되돌릴 수 없어요.", "Early warnings pause until you record 3 more times.\nThis can't be undone."),
            T.r("지우기", "Delete"), T.r("취소", "Cancel"), danger = true,
            details = T.r("'불편할 때 누르기' 기록과 탑승별 흔들림 노출량을 지워요.", "Deletes your 'I feel sick' records and the motion exposure of each ride."))
        val DLG_WITHDRAW get() = BdDialog.Spec(T.r("참여를 그만둘까요?", "Leave the study?"),
            T.r("보내기를 멈추고 서버 기록을 지워요.", "Sending stops and your server records are deleted."), T.r("그만두기", "Leave"), T.r("취소", "Cancel"), danger = true,
            details = ConsentText.WITHDRAW_BODY)
        val DLG_CLEAR_AI get() = BdDialog.Spec(T.r("학습 기록을 지울까요?", "Delete learning data?"),
            T.r("예보를 처음부터 다시 배워요.\n되돌릴 수 없어요.", "The forecast starts learning from scratch.\nThis can't be undone."),
            T.r("지우기", "Delete"), T.r("취소", "Cancel"), danger = true,
            details = T.r("멀미 예보와 맞는 완화법 찾기가 배운 탑승 기록(1분마다의 흔들림 요약, '불편할 때 누르기', 한 번 누르기)과 탈것을 고친 기록을 지워요.",
                "Deletes the ride data used by the sickness forecast and What helps me (per-minute motion summaries, 'I feel sick' taps, quick taps) and your vehicle corrections."))
        val DLG_NO_RECORDS get() = BdDialog.Spec(null, T.r("아직 기록이 없어요.", "No records yet."), T.r("확인", "OK"))
        val DLG_TILE get() = BdDialog.Spec(T.r("타일 추가 방법", "How to add the tile"), SystemActions.TILE_MANUAL_STEPS, T.r("확인", "OK"))
        private const val K_TAB = "tab"

        /** 이 화면이 사용자에게 보이는 중인지(업데이트가 쓰는 중에 앱을 닫지 않도록). */
        @Volatile var visible = false
            private set
    }
}
