package io.github.manaofacsha.ridedots.ui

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
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.ResearchStore
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.service.CueDiagnostics
import io.github.manaofacsha.ridedots.service.CueService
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
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        prefs.migrate()
        log = SessionLog(this)
        ui = MainUi(
            root = findViewById(R.id.mainRoot),
            prefs = prefs,
            onAction = ::onAction,
            onAutoUpdate = { Updater.setAuto(this, it); render() },
            onWifiOnly = { Updater.setWifiOnly(this, it) },
            onStudyWifi = { Research.setWifiOnly(this, it) },
        )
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

    override fun onResume() {
        super.onResume()
        visible = true
        if (!CueService.running) CueService.recoverOpenSession(this)
        CueService.listeners += refresh
        Updater.listeners += refresh
        Research.listeners += refresh
        Research.syncSoon(this)
        Updater.schedule(this)
        Updater.cleanupOld(this)
        Updater.checkAsync(this, Updater.Trigger.APP_OPEN)
        ui.syncControls()
        render()
    }

    override fun onPause() {
        visible = false
        handler.removeCallbacks(tick)
        CueService.listeners -= refresh
        Updater.listeners -= refresh
        Research.listeners -= refresh
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (ui.tab != 0) { ui.selectTab(0); return }
        if (CueService.running) Toast.makeText(this, "점은 계속 켜져 있어요. 끌 때는 알림이나 타일의 '정지'.", Toast.LENGTH_SHORT).show()
        @Suppress("DEPRECATION") super.onBackPressed()
    }

    private fun collect(): MainState {
        val d = CueDiagnostics
        val running = CueService.running
        val ready = Updater.ready(this)
        val rows = runCatching { log.readRows() }.getOrDefault(emptyList())
        val effect = if (rows.isEmpty()) null else EffectReport.build(rows)
        val doseRides = runCatching { io.github.manaofacsha.ridedots.dose.DoseHistory(this).read() }.getOrDefault(emptyList())
        val pattern = io.github.manaofacsha.ridedots.dose.OnsetModel.profile(doseRides)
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
            researchCount = rows.size,
            cuesShownRides = rows.count { it["condition"] == "cues_on" },
            cuesHiddenRides = rows.count { it["condition"] == "cues_off" },
            surveyedRides = rows.count { !it["misc_max"].isNullOrBlank() },
            effectHeadline = effect?.let { EffectReport.headline(it) }.orEmpty(),
            effectDetails = effect?.let { r -> EffectReport.details(r) { id -> Presets.byId(id)?.label ?: "직접 설정" } }.orEmpty() +
                EffectReport.implicitLines(rows),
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
                CueService.gaugeLine?.contains("불편 기록함") == true || CueService.onsetMarked),
            modelHeadline = AiText.modelHeadline(ai),
            modelDetails = AiText.modelDetails(ai),
            tailorHeadline = io.github.manaofacsha.ridedots.ai.Bandit.headline(ai.bandit, io.github.manaofacsha.ridedots.ai.Ai.tailorPause(prefs)),
            tailorDetails = if (ai.bandit.total < 1.0) emptyList() else io.github.manaofacsha.ridedots.ai.Bandit.details(ai.bandit),
            aiHasData = ai.rides.isNotEmpty(),
        )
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
        when (a) {
            UiAction.TOGGLE -> toggle()
            UiAction.OPEN_OVERLAY -> SystemActions.openOverlay(this)
            UiAction.OPEN_DIAG -> startActivity(Intent(this, DiagnosticsActivity::class.java))
            UiAction.OPEN_NOTIF_SETTINGS -> SystemActions.openNotifSettings(this)
            UiAction.OPEN_SURVEY -> startActivity(Intent(this, SurveyActivity::class.java))
            UiAction.INSTALL_UPDATE -> installNow()
            UiAction.ALLOW_UNKNOWN -> runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) }
            UiAction.CHECK_UPDATE -> Updater.checkAsync(this, Updater.Trigger.MANUAL)
            UiAction.RESEARCH_ON_REQUEST -> confirmResearch()
            UiAction.EXPORT -> export()
            UiAction.CLEAR -> confirmClear()
            UiAction.CLEAR_PATTERN -> BdDialog.show(this, DLG_CLEAR_PATTERN, onPositive = {
                io.github.manaofacsha.ridedots.dose.DoseHistory(this).clear(); render()
            })
            UiAction.ADD_TILE -> SystemActions.requestAddTile(this) { ok ->
                if (!ok) BdDialog.show(this, DLG_TILE)
                else Toast.makeText(this, "빠른 설정에 '멀미 점' 타일이 있어요.", Toast.LENGTH_SHORT).show()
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
            UiAction.STUDY_JOIN -> startActivity(Intent(this, ConsentActivity::class.java))
            UiAction.STUDY_SENT -> startActivity(Intent(this, SentDataActivity::class.java))
            UiAction.STUDY_PROFILE -> startActivity(Intent(this, ProfileActivity::class.java))
            UiAction.STUDY_RETRY -> { Research.syncSoon(this); Toast.makeText(this, "보내는 중이에요…", Toast.LENGTH_SHORT).show() }
            UiAction.STUDY_WITHDRAW -> BdDialog.show(this, DLG_WITHDRAW, onPositive = {
                Research.withdraw(this)
                render()
                Toast.makeText(this, "연구 참여를 그만뒀어요. 이제 아무것도 보내지 않아요.", Toast.LENGTH_LONG).show()
            })
            UiAction.LINK_PRIVACY -> SystemActions.openUrl(this, ConsentText.PRIVACY_URL)
            UiAction.SETTINGS_CHANGED -> {}
            UiAction.HOME_ONSET -> startActivity(Intent(this, BreathActivity::class.java)
                .putExtra(BreathActivity.EXTRA_ONSET, !CueService.onsetMarked))
            UiAction.CORRECT_CTX -> BdDialog.choose(this, "지금 무엇을 타고 있나요?",
                listOf("차·버스", "기차·전철", "배")) { k ->
                val c = listOf(io.github.manaofacsha.ridedots.context.Ctx.ROAD, io.github.manaofacsha.ridedots.context.Ctx.RAIL, io.github.manaofacsha.ridedots.context.Ctx.BOAT)[k]
                CueService.correctContext(this, c)
                Toast.makeText(this, "고쳤어요. 이번 탑승은 '${c.label}'(으)로 보고, 다음부터 비슷한 흔들림을 알아봐요.", Toast.LENGTH_LONG).show()
            }
            UiAction.UPDATE_BANNER -> if (ui.bannerInstall) installNow() else {
                Toast.makeText(this, "타는 중에는 설치하지 않아요. 내려서 '정지'를 누른 뒤 이 배너를 눌러 주세요.", Toast.LENGTH_LONG).show()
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
            BdDialog.show(this, BdDialog.Spec("알림을 허용해 주세요",
                "켜져 있는 동안 알림에 '정지'·'속 불편해요' 버튼이 보이고, 멀미 예보 미리 알림도 여기로 와요.\n\n허용하지 않아도 앱이나 빠른 설정 타일에서 끌 수 있습니다.",
                "계속"),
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
            log.clear(); prefs.pendingSurveyIds = emptyList(); prefs.openSessionRow = null; prefs.resetSchedule(); render()
        })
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
            putExtra(Intent.EXTRA_SUBJECT, "RideDots 연구 기록")
            clipData = ClipData.newRawUri("RideDots", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(send, "기록 내보내기"))
    }

    companion object {
        private const val REQ_NOTIF = 1

        // 확인 창 글(화면 캡처 테스트도 같은 글을 쓴다)
        val DLG_UNKNOWN_SOURCES = BdDialog.Spec("설치 허용이 한 번 필요해요",
            "1. 아래 '설정 열기'를 누르세요.\n2. 'RideDots' 의 '이 출처 허용'을 켜세요.\n3. 뒤로 가기로 돌아와 '지금 설치'를 다시 누르세요.\n\n한 번만 켜 두면, 안드로이드 12 이상에서는 다음부터 대부분 확인 창 없이 자동으로 업데이트됩니다.",
            "설정 열기", "나중에")
        val DLG_STOP_INSTALL = BdDialog.Spec("끄고 설치할까요?",
            "점 표시를 끄고 설치합니다. 설치하는 동안 앱이 잠깐 닫혔다 열립니다.", "끄고 설치", "나중에")
        val DLG_RESEARCH = BdDialog.Spec("연구 기록 켜기",
            "켜 두면 탑승할 때마다 아래 내용만 이 휴대폰 안에 저장합니다.\n\n" +
                "• 시작·끝 시각, 사용 시간, 화면이 꺼져 있던 시간\n• 흔들림 크기 요약(평균·상위 5%·최대, 움직인 비율)과 점이 보인 비율\n" +
                "• 센서 종류·샘플 수·센서 멈춤 횟수, 앱 버전\n" +
                "• 점 설정값·상황별 설정 이름, 이번 탑승 조건(점 보이기/숨기기)\n" +
                "• 탑승 끝에 가끔 누른 한 번(😀·😐·🤢), 설문을 켰다면 설문 답(멀미 정도 0~10, 탈것 종류, 화면으로 한 일)\n" +
                "• 설문 없이 쓰는 지표: 화면을 끊지 않고 본 최장 시간, 타는 중에 껐는지, 약한 신호(화면을 끄고 한동안 안 봄 등)\n\n" +
                "멀미 정도는 건강과 관련된 정보입니다. 위치, 이름, 연락처, 기기 번호는 저장하지 않으며 이 기록은 인터넷으로 보내지 않습니다('연구 참여'를 따로 켜고 동의한 경우에만 요약을 보냅니다). " +
                "직접 '기록 내보내기'를 눌러야만 파일이 밖으로 나가고, 언제든 '기록 모두 지우기'로 지울 수 있습니다. " +
                "속이 안 좋으면 언제든 실험을 멈추세요.",
            "동의하고 켜기", "취소")
        val DLG_CLEAR = BdDialog.Spec("기록을 모두 지울까요?",
            "기기에 저장된 연구 기록을 모두 지웁니다. 되돌릴 수 없습니다.", "지우기", "취소", danger = true)
        val DLG_CLEAR_PATTERN = BdDialog.Spec("멀미 패턴 기록을 지울까요?",
            "'속 불편해요' 기록과 탑승별 흔들림 노출량을 지웁니다. 미리 알림은 다시 3번 기록할 때까지 멈춥니다. 되돌릴 수 없습니다.",
            "지우기", "취소", danger = true)
        val DLG_WITHDRAW = BdDialog.Spec(ConsentText.WITHDRAW_TITLE, ConsentText.WITHDRAW_BODY, "그만두고 지우기", "취소", danger = true)
        val DLG_CLEAR_AI = BdDialog.Spec("예보·맞춤 학습 기록을 지울까요?",
            "멀미 예보와 맞춤 찾기가 배운 탑승 기록(1분마다의 흔들림 요약·'속 불편해요'·한 번 누르기)과 탈것 고친 기록을 지웁니다. 예보는 처음(일반 기준)부터 다시 배워요. 되돌릴 수 없습니다.",
            "지우기", "취소", danger = true)
        val DLG_NO_RECORDS = BdDialog.Spec(null, "아직 저장된 기록이 없습니다.", "확인")
        val DLG_TILE = BdDialog.Spec("타일은 이렇게 추가해요", SystemActions.TILE_MANUAL_STEPS, "확인")
        private const val K_TAB = "tab"

        /** 이 화면이 사용자에게 보이는 중인지(업데이트가 쓰는 중에 앱을 닫지 않도록). */
        @Volatile var visible = false
            private set
    }
}
