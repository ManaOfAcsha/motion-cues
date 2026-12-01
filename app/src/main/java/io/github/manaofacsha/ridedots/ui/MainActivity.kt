package io.github.manaofacsha.ridedots.ui

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.CsvProvider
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
        log = SessionLog(this)
        ui = MainUi(
            root = findViewById(R.id.mainRoot),
            prefs = prefs,
            onAction = ::onAction,
            onAutoUpdate = { Updater.setAuto(this, it); render() },
            onWifiOnly = { Updater.setWifiOnly(this, it) },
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
                pendingSurveys = prefs.pendingSurveyIds.size,
                updateReadyName = ready?.name,
            ),
            fallback = CueService.fallbackMode,
            versionName = BuildConfig.VERSION_NAME,
            researchCount = rows.size,
            cuesShownRides = rows.count { it["condition"] == "cues_on" },
            cuesHiddenRides = rows.count { it["condition"] == "cues_off" },
            surveyedRides = rows.count { !it["misc_max"].isNullOrBlank() },
            autoUpdate = Updater.isAuto(this),
            wifiOnly = Updater.isWifiOnly(this),
            updateStatus = Updater.status(this),
            updateChanges = ready?.changes.orEmpty(),
            canInstall = UpdateInstaller.canInstall(this),
            installing = UpdateInstaller.installing,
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
            UiAction.ADD_TILE -> SystemActions.requestAddTile(this) { ok ->
                if (!ok) AlertDialog.Builder(this).setTitle("타일은 이렇게 추가해요")
                    .setMessage(SystemActions.TILE_MANUAL_STEPS).setPositiveButton("확인", null).show()
                else Toast.makeText(this, "빠른 설정에 '멀미 점' 타일이 있어요.", Toast.LENGTH_SHORT).show()
            }
            UiAction.BATTERY -> SystemActions.openAppDetails(this)
            UiAction.ONBOARDING -> startActivity(Intent(this, OnboardingActivity::class.java))
            UiAction.LINK_SOURCE -> SystemActions.openUrl(this, MainUi.REPO_URL)
            UiAction.LINK_RESEARCH -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/RESEARCH.md")
            UiAction.LINK_PROTOCOL -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/blob/main/docs/STUDY_PROTOCOL.md")
            UiAction.LINK_RELEASES -> SystemActions.openUrl(this, "${MainUi.REPO_URL}/releases")
            UiAction.SETTINGS_CHANGED -> {}
            UiAction.TAB_CHANGED -> render()
        }
    }

    private fun installNow() {
        val r = Updater.ready(this) ?: return
        if (!UpdateInstaller.canInstall(this)) {
            AlertDialog.Builder(this)
                .setTitle("설치 허용이 한 번 필요해요")
                .setMessage("1. 아래 '설정 열기'를 누르세요.\n2. 'RideDots' 의 '이 출처 허용'을 켜세요.\n3. 뒤로 가기로 돌아와 '지금 설치'를 다시 누르세요.\n\n한 번만 켜 두면, 안드로이드 12 이상에서는 다음부터 대부분 확인 창 없이 자동으로 업데이트됩니다.")
                .setPositiveButton("설정 열기") { _, _ -> runCatching { startActivity(UpdateInstaller.unknownSourcesSettings(this)) } }
                .setNegativeButton("나중에", null)
                .show()
            return
        }
        if (CueService.running) {
            AlertDialog.Builder(this)
                .setMessage("점 표시를 끄고 설치할까요? 설치하는 동안 앱이 잠깐 닫혔다 열립니다.")
                .setPositiveButton("끄고 설치") { _, _ ->
                    CueService.stop(this)
                    window.decorView.postDelayed({ UpdateInstaller.install(this, r) }, 1500)
                }
                .setNegativeButton("나중에", null)
                .show()
            return
        }
        UpdateInstaller.install(this, r)
    }

    private fun toggle() {
        if (CueService.running) {
            CueService.stop(this)
            return
        }
        if (!SystemActions.hasOverlay(this)) {
            SystemActions.openOverlay(this)
            return
        }
        // 온보딩을 건너뛴 사람만: 처음 시작할 때 한 번, 이유와 함께 알림 권한을 묻는다.
        if (Build.VERSION.SDK_INT >= 33 && !prefs.notifRequested && !SystemActions.notifGranted(this)) {
            prefs.notifRequested = true
            AlertDialog.Builder(this)
                .setTitle("알림을 허용해 주세요")
                .setMessage("켜져 있는 동안 알림에 '정지' 버튼이 보여서 바로 끌 수 있어요. 탑승 후 설문 알림도 여기로 옵니다.\n\n허용하지 않아도 앱이나 빠른 설정 타일에서 끌 수 있습니다.")
                .setPositiveButton("계속") { _, _ ->
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIF)
                }
                .setOnDismissListener { CueService.start(this) }
                .show()
            return
        }
        CueService.start(this)
    }

    private fun confirmResearch() {
        AlertDialog.Builder(this)
            .setTitle("연구 기록 켜기")
            .setMessage(
                "켜 두면 탑승할 때마다 아래 내용만 이 휴대폰 안에 저장합니다.\n\n" +
                    "• 시작·끝 시각, 사용 시간, 화면이 꺼져 있던 시간\n• 흔들림 크기 요약(평균·상위 5%·최대, 움직인 비율)과 점이 보인 비율\n" +
                    "• 센서 종류·샘플 수·센서 멈춤 횟수, 앱 버전\n" +
                    "• 점 설정값·상황별 설정 이름, 이번 탑승 조건(점 보이기/숨기기)\n" +
                    "• 탑승 후 설문(멀미 정도 0~10, 탈것 종류, 화면으로 한 일)\n\n" +
                    "멀미 정도는 건강과 관련된 정보입니다. 위치, 이름, 연락처, 기기 번호는 저장하지 않으며 인터넷으로 보내지 않습니다. " +
                    "직접 '기록 내보내기'를 눌러야만 파일이 밖으로 나가고, 언제든 '기록 모두 지우기'로 지울 수 있습니다. " +
                    "속이 안 좋으면 언제든 실험을 멈추세요."
            )
            .setPositiveButton("동의하고 켜기") { _, _ -> prefs.researchEnabled = true; render() }
            .setNegativeButton("취소") { _, _ -> ui.setResearchSwitch(false) }
            .setOnCancelListener { ui.setResearchSwitch(false) }
            .show()
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("기록을 모두 지울까요?")
            .setMessage("기기에 저장된 연구 기록을 모두 지웁니다. 되돌릴 수 없습니다.")
            .setPositiveButton("지우기") { _, _ ->
                log.clear(); prefs.pendingSurveyIds = emptyList(); prefs.openSessionRow = null; prefs.resetSchedule(); render()
            }
            .setNegativeButton("취소", null)
            .show()
    }

    private fun export() {
        if (log.count() == 0) {
            AlertDialog.Builder(this).setMessage("아직 저장된 기록이 없습니다.").setPositiveButton("확인", null).show()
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
        private const val K_TAB = "tab"

        /** 이 화면이 사용자에게 보이는 중인지(업데이트가 쓰는 중에 앱을 닫지 않도록). */
        @Volatile var visible = false
            private set
    }
}
