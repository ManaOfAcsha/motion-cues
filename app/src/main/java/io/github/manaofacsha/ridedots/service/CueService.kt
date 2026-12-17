package io.github.manaofacsha.ridedots.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.Display
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.ai.Bandit
import io.github.manaofacsha.ridedots.ai.Forecast
import io.github.manaofacsha.ridedots.ai.Remedy
import io.github.manaofacsha.ridedots.ai.RideRecord
import io.github.manaofacsha.ridedots.ai.RideTracker
import io.github.manaofacsha.ridedots.context.PersonalContextStore
import io.github.manaofacsha.ridedots.context.ContextDetector
import io.github.manaofacsha.ridedots.context.Ctx
import io.github.manaofacsha.ridedots.dose.DoseHistory
import io.github.manaofacsha.ridedots.settings.Presets
import io.github.manaofacsha.ridedots.dose.MotionDose
import io.github.manaofacsha.ridedots.dose.OnsetModel
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.motion.CuePipeline
import io.github.manaofacsha.ridedots.motion.HorizonTracker
import io.github.manaofacsha.ridedots.motion.LowPass
import io.github.manaofacsha.ridedots.motion.RateMeter
import io.github.manaofacsha.ridedots.motion.RecoveryPlanner
import io.github.manaofacsha.ridedots.motion.SensorWatchdog
import io.github.manaofacsha.ridedots.motion.SessionStats
import io.github.manaofacsha.ridedots.motion.Vec3
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.ResearchMetrics
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.ui.DotsOverlayView
import io.github.manaofacsha.ridedots.ui.MainActivity
import io.github.manaofacsha.ridedots.ui.SurveyActivity
import java.util.UUID
import kotlin.math.sqrt

/**
 * 포그라운드 서비스: 센서 → 계산 → 다른 앱 위 오버레이(좌우 가장자리 띠 두 개, 터치 통과).
 * 네트워크를 쓰지 않으며, 연구 기록이 켜진 경우에만 세션 요약을 기기 안에 남긴다.
 */
class CueService : Service(), SensorEventListener, SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var prefs: Prefs
    private lateinit var sensors: SensorManager
    private var wm: WindowManager? = null
    private val overlays = mutableListOf<DotsOverlayView>()
    private var overlayDensityDpi = 0

    private val pipeline = CuePipeline()
    private val processor get() = pipeline.processor
    private var stats = SessionStats()
    private var watchdog = SensorWatchdog()
    private val accelRate = RateMeter()
    private val gyroRate = RateMeter()
    private val gravityRate = RateMeter()
    private var autoHidePref = true
    private var horizonPref = false
    private val horizon = HorizonTracker()
    // 2026-12-17 XR 시제품(실험): XR 기기면 점 창 하나(XrCueView)·지구 고정 수평선·자동 투명화
    private var xrMode = false
    private var horizonLinePref = false
    /** 지구 고정 수평선용: 중력 센서(TYPE_GRAVITY = 자이로 융합으로 선형 가속을 뺀 중력)를 한 번 더 부드럽게(0.25초) — 제동·커브에 선이 튀지 않게. */
    private val horizonLine = HorizonTracker(smoothTauSec = 0.25f)
    private var seeThroughPref = false
    private val seeThrough = io.github.manaofacsha.ridedots.motion.SeeThroughDetector()
    private var lastGyroRate = 0f
    // v0.16.0 밤·터널에 맞추기(설정, 기본 꺼짐): 시계 + 기기 안 태양 계산 + 주변 밝기 + 근접 센서 → 바깥이 잘 안 보이는 정도(0..1)
    private var visPref = false
    private val vis = io.github.manaofacsha.ridedots.context.OutsideVisibility()
    private var visSensorsOn = false
    private var proxMax = 5f
    private var lastVisUpdateMs = 0L
    private var lastVisLogMs = 0L
    private var appliedAlpha = -1f
    /** 디버그 센서 재생이 정한 '지금 시각'(밤 구간 시험용). Long.MIN_VALUE 면 실제 시계. */
    @Volatile private var debugClockEpochMs = Long.MIN_VALUE
    private var debugClockSetAtMs = 0L
    /** 디버그 센서 재생 중이면 실제 센서 값은 무시한다(디버그 빌드만). */
    @Volatile private var replayActive = false
    private var lastFrameAtMs = Long.MIN_VALUE
    private var lastRecoveredNoticeMs = Long.MIN_VALUE / 2
    // v0.6.2 화면 켜짐 회복·그리기 감시·진단 기록
    private var planner = RecoveryPlanner()
    private val drawRate = RateMeter()
    private var displayListener: DisplayManager.DisplayListener? = null
    private var lastDisplayState = Display.STATE_UNKNOWN
    private var lastRateLogMs = 0L
    private var altSensorDelay = false
    private val handler = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            onTick()
            handler.postDelayed(this, 1000)
        }
    }

    // 센서 상태
    private var gravity: Vec3? = null
    private var useFallback = false
    private var hasGyro = false
    private val fallbackGravity = LowPass(0.3f)
    private var lastFallbackNs = 0L
    private var lastPermCheckMs = 0L
    private var lastCheckpointMs = 0L
    private var screenOn = true
    private var screenOffSinceMs = 0L
    private var screenOffTotalMs = 0L

    // 이번 탑승의 고정값(시작 시점 스냅샷) — 연구 기록용
    private var sessionId = ""
    private var sessionStartMs = 0L
    private var research = false
    private var showCues = true
    private var assignment = "manual"
    private var scheduleIndex = 0
    private var overlayOk = false
    private var settingsChanged = false
    private var presetAtStart = ""
    /** 시작 시점 설정 스냅샷(연구 기록은 이 값을 쓴다 — v0.2.2, 전에는 끝날 때 값을 썼다). */
    private var startDotSize = 0
    private var startDotCount = 0
    private var startOpacity = 0
    private var startSens = 0
    private var startAutoHide = true
    private var startCutoff = 0f
    private var startHorizon = false

    // v0.5.0 멀미 게이지·미리 알림
    private val dose = MotionDose()
    /** v0.7.0 연구 참여용 흔들림 요약(0.1~0.5 Hz MSDV·저주파·폰 기울기) — 기기 안 기록에만 쓰고, 참여자만 요약을 보낸다 */
    private val rmetrics = ResearchMetrics()
    private var profile = OnsetModel.profile(emptyList())
    private var onsetDose: Double? = null
    private var onsetSec: Double? = null
    private var warnedSec: Double? = null
    private var lastGaugeNotifyMs = 0L
    private var lastDoseSaveMs = 0L

    // v0.6.0 상황 인식
    private val ctxDet = ContextDetector()
    private val magRate = RateMeter()
    /** 지금 자동으로 '기차·배' 설정을 쓰는 중인지 */
    private var ctxOverride = false
    private var autoAdjustedMs = 0L
    private var overrideSinceMs = 0L
    private var gotOffNotified = false

    // v0.8.0 기기 안 AI: 멀미 예보·맞춤 찾기·탈것 개인 보정
    private var tracker = RideTracker(0)
    private var aiSnap: Ai.Snapshot? = null
    private var remedy = Remedy.UNIFORM
    private var chosenByBandit = false
    /** 이번 탑승에서 맞춤 찾기가 정한 점 모양·수평선(null = 사용자 설정 그대로) */
    private var remedyDepth: Boolean? = null
    private var remedyHorizon: Boolean? = null
    /** 점은 시스템 것(안드로이드 Motion Assist 등) 쓰고 예보만 */
    private var systemMode = false
    private var lastForecastMinute = -1

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        CrashKeeper.install(this)
        prefs = Prefs(this)
        prefs.migrate()
        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
        if (io.github.manaofacsha.ridedots.BuildConfig.DEBUG) debugInstance = this
        live = this
    }

    /** XR 점 창에 지금 앱 창 상태를 넘긴다(메인 스레드). */
    private fun pushXrPanel() {
        val p = xrPanel
        for (v in overlays) (v as? io.github.manaofacsha.ridedots.ui.XrCueView)?.setPanel(p)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything("user")
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_ONSET) {
            if (running) markOnset() else stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_BREATH) {
            if (running) tracker.onBreathOpened(rideSec()) else stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_CORRECT) {
            val c = runCatching { Ctx.valueOf(intent.getStringExtra(EXTRA_CTX).orEmpty()) }.getOrNull()
            if (running && c != null && c.vehicle) correctContext(c) else if (!running) stopSelf()
            return START_NOT_STICKY
        }
        // startForegroundService 로 시작된 경우 항상 startForeground 를 먼저 불러야 한다(빠른 두 번 누름 대비).
        startInForeground()
        if (intent?.action == ACTION_RESTART) {
            if (running) { manualRestart(); return START_NOT_STICKY }
            diag("알림 '다시 시작' 누름(꺼져 있었음) → 새로 시작")
        }
        if (running) return START_STICKY
        // v0.15.0: 시스템이 앱을 끈 뒤 다시 살린 경우(intent=null). 사용자가 켜 둔 상태였을 때만 이어서 켠다.
        if (intent == null && !prefs.wasRunning) {
            stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            return START_NOT_STICKY
        }
        if (intent == null) diag("시스템이 앱을 다시 살림 → 이어서 켬")
        begin()
        // START_STICKY: 메모리 부족이나 절전으로 꺼지면 시스템이 다시 살린다(전에는 알림도 없이 점이 사라졌다).
        return if (running) START_STICKY else START_NOT_STICKY
    }

    private fun startInForeground() {
        val n = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, n)
        }
    }

    private fun begin() {
        recoverOpenSession(this)
        running = true
        prefs.wasRunning = true
        sessionId = UUID.randomUUID().toString().substring(0, 8)
        sessionStartMs = System.currentTimeMillis()
        sessionStartElapsed = SystemClock.elapsedRealtime()
        stats = SessionStats()
        watchdog = SensorWatchdog()
        planner = RecoveryPlanner()
        processor.reset()
        gravity = null
        lastFrameAtMs = Long.MIN_VALUE
        settingsChanged = false
        screenOn = true; screenOffTotalMs = 0L
        presetAtStart = prefs.currentPresetId()
        startDotSize = prefs.dotSizeDp; startDotCount = prefs.dotCount; startOpacity = prefs.opacityPct
        startSens = prefs.sensitivityPct; startAutoHide = prefs.autoHide; startCutoff = prefs.cutoffDeciHz / 10f
        startHorizon = prefs.horizon
        vis.reset(); appliedAlpha = -1f
        horizon.reset()
        horizonLine.reset(); seeThrough.reset(); publishSeeThrough(0f, false)
        dose.reset()
        rmetrics.reset()
        profile = runCatching { OnsetModel.profile(DoseHistory(this).read()) }.getOrDefault(OnsetModel.profile(emptyList()))
        onsetDose = null; onsetSec = null; warnedSec = null
        lastGaugeNotifyMs = 0L; lastDoseSaveMs = 0L
        gaugeLine = null
        ctxDet.reset(); ctxOverride = false; autoAdjustedMs = 0L; gotOffNotified = false
        lowSinceMs = Long.MIN_VALUE; postureNudged = false
        currentContext = Ctx.UNKNOWN
        // 점 표시 중에는 업데이트 설치 확인 알림을 눌러 앱이 갑자기 꺼지지 않게 치운다(정지하면 다시 알린다).
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(io.github.manaofacsha.ridedots.update.Updater.NOTIF_ID) }

        // v0.7.0: 연구 참여 중이면 기기 안 탑승 기록도 남긴다(그래야 요약을 보낼 수 있음).
        // 단 '효과 확인(연구 기록)'을 켜지 않은 참여자는 점을 숨기는 비교 탑승 없이 늘 점을 보인다(참여해도 앱 동작은 같게).
        research = prefs.researchEnabled || Research.participating(this)
        // v0.8.0 '점은 시스템 것 쓰고 예보·맞춤만': 점 창을 띄우지 않는다(무작위 비교 배정도 쓰지 않는다 — 조건이 섞이지 않게).
        systemMode = prefs.systemDots
        // v0.14.0 회장 지시(2026-12-02 '점은 무조건 떠야지, 연구 때문에 주객전도'): 비교용 '점 숨김' 탑승을 없앴다.
        // 점을 안 띄우는 경우는 사용자가 직접 고른 '예보만 쓰기(점은 폰 기본 기능)' 하나뿐이다.
        if (systemMode) {
            showCues = false; assignment = "manual"; scheduleIndex = 0
        } else {
            showCues = true; assignment = "manual"; scheduleIndex = 0
        }

        // v0.8.0 기기 안 AI 준비: 지난 기록으로 예보 모델 학습, 맞춤 찾기(켜져 있고 쉴 이유가 없을 때만) 완화법 고르기.
        // 학습(탑승이 많으면 1초 가까이 걸릴 수 있음)은 백그라운드에서. 끝나면 맞춤 찾기 완화법을 정해 바로 반영한다.
        aiSnap = null
        tracker = RideTracker(java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY))
        lastForecastMinute = -1
        forecastNow = null
        onsetMarked = false
        chosenByBandit = false; remedyDepth = null; remedyHorizon = null
        remedy = Ai.currentRemedy(prefs)
        remedyNow = null
        val sid = sessionId
        val app = applicationContext
        Thread {
            val snap = runCatching { Ai.snapshot(app) }.getOrNull()
            handler.post {
                if (!running || sessionId != sid || snap == null) return@post
                aiSnap = snap
                if (prefs.tailor && Ai.tailorPause(prefs) == null && showCues && tracker.minutes.isEmpty()) {
                    remedy = Bandit.choose(snap.bandit, kotlin.random.Random(System.nanoTime()))
                    chosenByBandit = true
                    remedyDepth = remedy == Remedy.DEPTH
                    remedyHorizon = remedy == Remedy.HORIZON
                    remedyNow = remedy
                    applySettings()
                    diag("맞춤 찾기: 이번 탑승 ${remedy.short}")
                    runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).notify(NOTIF_ID, buildNotification()) }
                }
            }
        }.start()
        ctxDet.personal = runCatching { PersonalContextStore(java.io.File(filesDir, PersonalContextStore.FILE_NAME)).load() }.getOrNull()

        applySettings()
        overlayOk = false
        if (showCues) {
            if (!Settings.canDrawOverlays(this) || !addOverlay()) {
                // 점을 띄울 수 없으면 '켜짐'인 척하지 않고 멈춘 뒤 이유를 알린다.
                running = false; prefs.wasRunning = false
                // 시작에 실패한 탑승은 배정을 쓰지 않은 것으로 되돌린다(무작위 균형이 몰래 깨지지 않게).
                postProblemNotification(T.r("점을 띄우지 못했어요", "Couldn't show the dots"), T.r("'다른 앱 위에 표시'를 켜 주세요", "Turn on \"Display over other apps\""))
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                notifyStateChanged()
                return
            }
            overlayOk = true
        }
        val now = SystemClock.elapsedRealtime()
        pipeline.autoHide.poke(now) // 켠 직후 30초는 보여서 동작을 확인할 수 있게
        lastPermCheckMs = now; lastCheckpointMs = now
        CueDiagnostics.startedAtMs = now
        // v0.13.1: 첫 센서 값이 오기 전에는 '보임'으로 시작(전에는 기본값 false 라 점이 떠 있어도 홈에 '조용해서 점 숨김'이 떴다).
        CueDiagnostics.active = true; CueDiagnostics.fade = 1f; CueDiagnostics.resting = false
        altSensorDelay = false
        registerSensors()
        watchdog.arm(now)
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 1000)
        diag("시작 v${BuildConfig.VERSION_NAME} · 점 ${if (showCues) "표시" else "안 띄움(예보만 쓰기)"} · 센서 ${CueDiagnostics.sensorSource}")
        registerScreenSignals()
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        // 알림 문구가 이번 탑승 조건을 반영하도록 다시 붙인다
        startInForeground()
        if (research) checkpoint()
        notifyStateChanged()
    }

    /** 센서를 붙인다. 하나라도 등록에 실패하면 false(진단 화면에 표시). */
    private fun registerSensors(): Boolean {
        // v0.6.2: 감시견 2단계에서는 다른 지연값(UI, 약 16 Hz)으로 붙여 본다(같은 값으로는 계속 안 오는 기기 대비 [추정]).
        val delay = if (altSensorDelay) SensorManager.SENSOR_DELAY_UI else SensorManager.SENSOR_DELAY_GAME
        val linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val grav = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        useFallback = linear == null || grav == null
        hasGyro = gyro != null
        pipeline.hasGyro = hasGyro
        var ok = true
        if (!useFallback) {
            ok = sensors.registerListener(this, linear, delay) and
                sensors.registerListener(this, grav, delay)
        } else {
            // 가속도계만 있는 기기: 느린 저역 필터로 중력을 추정해 뺀다(정확도 낮음 — 화면에 '간이 센서'로 표시).
            fallbackGravity.reset(); lastFallbackNs = 0L
            val acc = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            ok = acc != null && sensors.registerListener(this, acc, delay)
        }
        // v0.3.2: 자이로도 GAME 속도(약 50 Hz). 흔들기 시작을 늦게 알면(UI 속도 ≈60 ms 간격) 그 사이 가속이 들어와 점이 튄다.
        // v0.6.0 상황 인식: 자기장 세기(교류 전철의 전류가 만드는 출렁임). 권한 필요 없음.
        // GAME 속도(약 50 Hz): 교류 성분(60 Hz 등)이 접혀서라도 세기 출렁임으로 보이게(Czybik 등 2026 은 16.7 Hz 성분으로 판별).
        // v0.15.0 배터리: 자기장은 기차 판별에만 쓰므로 '탈것 자동 인식'을 켰을 때만 받는다.
        if (prefs.autoContext) sensors.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        if (gyro != null && !sensors.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)) {
            // 자이로만 실패하면 손 억제 없이 계속(점은 움직인다).
            hasGyro = false; pipeline.hasGyro = false
        }
        fallbackMode = useFallback
        CueDiagnostics.sensorSource = if (useFallback) T.r("가속도계만(간이)", "Accelerometer only (basic)") else T.r("선형 가속과 중력", "Linear acceleration and gravity")
        CueDiagnostics.registerOk = ok
        // v0.16.0 밤·터널용 빛·근접 센서는 설정을 켠 경우에만(전체 해제 뒤 불리므로 상태를 먼저 비운다).
        visSensorsOn = false
        updateVisibilitySensors()
        return ok
    }

    /** 센서를 떼었다가 다시 붙인다(감시견). 필터는 초기화, 보임 상태는 유지. */
    private fun reRegisterSensors(now: Long, alt: Boolean = false) {
        altSensorDelay = alt
        sensors.unregisterListener(this)
        gravity = null
        pipeline.resetFilters()
        horizon.reset()
        registerSensors()
        watchdog.arm(now)
    }

    /** 1초마다: 화면 상태 확인(보조), 센서 감시견, 그리기 감시, 권한 확인, 진단 값·기록 갱신. */
    private fun onTick() {
        val now = SystemClock.elapsedRealtime()
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        val interactive = pm.isInteractive
        // 디스플레이 상태(통화 중 근접 센서로 화면만 꺼진 경우도 '꺼짐')
        val displayOn = isOnState(defaultDisplayState())
        val wantOn = interactive && displayOn
        // 방송·디스플레이 신호를 놓쳐도 1초 점검이 상태를 맞춘다(주 경로는 신호 — v0.6.2).
        if (wantOn != screenOn) { if (wantOn) onWake("1초 점검") else onScreenOff("1초 점검") }
        val locked = (getSystemService(KEYGUARD_SERVICE) as android.app.KeyguardManager).isKeyguardLocked
        val watching = screenOn && wantOn
        when (watchdog.check(now, watching)) {
            SensorWatchdog.Action.REREGISTER -> {
                // v0.15.0: 센서가 멈춰도 점은 숨기지 않는다(회장 지시 '점은 무조건 떠야지'). 원인은 진단 기록에만 남긴다.
                diag("센서 멈춤 ${watchdog.lastEventAgeMs(now) / 1000}초 → 1단계: 센서 다시 등록")
                reRegisterSensors(now)
            }
            SensorWatchdog.Action.REREGISTER_ALT -> {
                diag("센서 계속 안 옴 → 2단계: 포그라운드 다시 알림 + 다른 속도(UI)로 재등록")
                runCatching { startInForeground() }.onFailure { diag("startForeground 실패: ${it.javaClass.simpleName}") }
                reRegisterSensors(now, alt = true)
            }
            SensorWatchdog.Action.REPORT_FAILED -> {
                diag("센서 회복 실패 → 3단계: '누르면 다시 시작' 알림 + 재등록")
                postRestartNotification(
                    T.r("점이 멈췄어요", "Dots stopped"),
                    T.r("센서 신호가 없어요. 누르면 다시 시작해요", "No sensor signal. Tap to restart"),
                )
                reRegisterSensors(now)
            }
            else -> {}
        }
        // 그리기 감시(v0.6.2): 센서는 오는데 실제 그리기가 2초 넘게 없으면 점 창을 다시 만든다.
        if (overlays.isNotEmpty()) {
            val visible = overlays.any { it.currentFade > 0f && it.windowVisible }
            if (watching && !locked) for (v in overlays) v.heartbeat()
            val pendingAge = overlays.maxOf { if (it.pendingDrawSinceMs == Long.MIN_VALUE) -1L else now - it.pendingDrawSinceMs }
            val sensorAge = if (lastFrameAtMs == Long.MIN_VALUE) -1L else now - lastFrameAtMs
            when (planner.checkDraw(now, watching && !locked, visible, sensorAge, pendingAge)) {
                RecoveryPlanner.Act.RECREATE_WINDOWS -> {
                    diag("그리기 멈춤 ${pendingAge / 1000f}초(센서는 수신 중) → 점 창 다시 만들기")
                    recreateWindows()
                }
                RecoveryPlanner.Act.NOTIFY_STUCK -> {
                    diag("점 창을 다시 만들어도 그려지지 않음 → '누르면 다시 시작' 알림")
                    postRestartNotification(
                        T.r("점이 멈췄어요", "Dots stopped"),
                        T.r("점 그리기가 멈췄어요. 누르면 다시 시작해요", "Drawing stopped. Tap to restart"),
                    )
                }
                else -> {}
            }
        }
        drawRate.roll(now)
        accelRate.roll(now); gyroRate.roll(now); gravityRate.roll(now)
        val d = CueDiagnostics
        d.accelPerSec = accelRate.perSec; d.gyroPerSec = gyroRate.perSec; d.gravityPerSec = gravityRate.perSec
        d.lastFrameAgeMs = if (lastFrameAtMs == Long.MIN_VALUE) -1 else now - lastFrameAtMs
        d.stalls = watchdog.stalls; d.failures = watchdog.failures; d.recoveries = watchdog.recoveries
        d.stalledNow = watchdog.stalled
        d.screenOn = screenOn
        d.windowsInList = overlays.size
        d.drawPerSec = drawRate.perSec
        d.wakes = planner.wakes; d.drawStalls = planner.drawStalls; d.recreates = planner.recreates
        d.altSensorDelay = altSensorDelay
        // 진단 기록: 화면 켜짐 동안 5초마다 센서·그리기 초당 횟수(화면 꺼짐 중엔 쉼)
        if (screenOn && now - lastRateLogMs >= 5_000L) {
            lastRateLogMs = now
            diag("수신/초 가속 ${accelRate.perSec.toInt()} 중력 ${gravityRate.perSec.toInt()} 자이로 ${gyroRate.perSec.toInt()} · 그리기/초 ${drawRate.perSec.toInt()}" +
                " · 진하기 ${((overlays.firstOrNull()?.currentFade ?: 0f) * 100).toInt()}%" +
                " · 마지막 계산 ${if (lastFrameAtMs == Long.MIN_VALUE) "없음" else "${(now - lastFrameAtMs) / 1000f}초 전"}" +
                (if (locked) " · 잠금화면" else "") + (if (watchdog.stalled) " · 센서멈춤" else ""))
        }
        d.bias = processor.biasMagnitude

        if (now - lastPermCheckMs > 3000) {
            lastPermCheckMs = now
            if (overlayOk && !Settings.canDrawOverlays(this)) {
                postProblemNotification(T.r("점이 꺼졌어요", "Dots turned off"), T.r("'다른 앱 위에 표시'가 꺼졌어요", "\"Display over other apps\" was turned off"))
                stopEverything("overlay_lost")
                return
            }
        }
        doseTick(now)
        if (research && now - lastCheckpointMs > 60_000) {
            lastCheckpointMs = now
            checkpoint()
        }
        if (now - lastTailSaveMs > 60_000) { lastTailSaveMs = now; CrashKeeper.saveTail(this) }
    }
    private var lastTailSaveMs = 0L

    /** 10초 창마다: 자동 맞춤 갱신, 진단 값, '내린 것 같아요'. */
    private fun onContextWindow() {
        val c = ctxDet.stable
        currentContext = c
        val d = CueDiagnostics
        d.context = c.label
        d.contextWindow = ctxDet.lastWindow.label
        d.contextFeatures = ctxDet.lastFeatures?.let {
            String.format(java.util.Locale.US, T.r("상하 %.2f m/s², 리듬 %.1f Hz, 수평 %.2f, 자기장 %s, 기울기 %.1f°, 손 %d%%",
                    "vertical %.2f m/s², rhythm %.1f Hz, horizontal %.2f, magnetic %s, tilt %.1f°, hand %d%%"),
                it.vertStd, it.vertFreq, it.horizRms, if (it.magStd < 0) T.r("없음", "none") else String.format(java.util.Locale.US, "%.1fµT", it.magStd),
                it.tiltStdDeg, (it.handFraction * 100).toInt())
        } ?: "-"
        // 자동 맞춤: 연구의 무작위 비교 중에는 설정을 바꾸지 않는다(비교가 섞이지 않게).
        val want = prefs.autoContext && !(research && assignment == "random_block") && (c == Ctx.RAIL || c == Ctx.BOAT)
        if (want != ctxOverride) {
            val nowMs = SystemClock.elapsedRealtime()
            if (ctxOverride) autoAdjustedMs += nowMs - overrideSinceMs else overrideSinceMs = nowMs
            ctxOverride = want
            applySettings()
        }
        // 내린 것 같음: 탈것으로 3분 이상 탄 뒤, 걷기·멈춤이 2분 넘게 이어지면 한 번 묻는다(자동으로 끄지는 않는다).
        if (!gotOffNotified && ctxDet.vehicleSec >= 180 && ctxDet.offVehicleSec >= 120) {
            gotOffNotified = true
            postGotOffNotification()
        }
        if (c.vehicle && gotOffNotified) {
            gotOffNotified = false
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(GOTOFF_NOTIF_ID) }
        }
    }

    private fun postGotOffNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureAlertChannel(nm)
        val stop = PendingIntent.getService(
            this, 7, Intent(this, CueService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = T.r("${ctxDet.stable.label} 2분째예요. 다 왔으면 끄세요", "${ctxDet.stable.label} for 2 min. Turn off if you've arrived")
        val n = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(T.r("내리셨나요?", "Did you get off?"))
            .setContentText(text)
            .setAutoCancel(true)
            .setTimeoutAfter(30 * 60_000L)
            .addAction(Notification.Action.Builder(null, T.r("정지", "Stop"), stop).build())
            .build()
        runCatching { nm.notify(GOTOFF_NOTIF_ID, n) }
    }

    /** 탑승 경과(초). 벽시계가 바뀌어도 흔들리지 않게 부팅 후 경과 시계로 잰다(레드팀 ML L1). */
    private fun rideSec(): Double = (SystemClock.elapsedRealtime() - sessionStartElapsed) / 1000.0
    private var sessionStartElapsed = 0L

    /** 1초마다: 미리 알림 판정, 15초마다 알림의 게이지 문구, 1분마다 패턴 기록 중간 저장. */
    private fun doseTick(now: Long) {
        val c = ctxDet.stable
        tracker.tick(rideSec(), dose.dose, rmetrics.lowFreqShare, screenOn, c)
        // v0.8.0 멀미 예보: 1분마다 다시 계산(기기 안 모델).
        val cur = tracker.current
        val snap = aiSnap
        if (cur != null && snap != null && cur.minute != lastForecastMinute) {
            lastForecastMinute = cur.minute
            forecastNow = runCatching { Forecast.now(snap.trained, cur, tracker.startHour) }.getOrNull()
        }
        val fc = forecastNow
        val warnAt = profile.warnDose
        // 미리 알림: 예보가 '곧 불편'(이른 알림 완화법이면 더 일찍)이 되거나, 예전 방식(노출량이 이른 시작점의 80%)에 닿으면 한 번.
        val warnP = if (remedy == Remedy.EARLY) EARLY_WARN_P else Forecast.SOON_P
        val byForecast = fc != null && c != Ctx.WALKING && c != Ctx.STILL && fc.p >= warnP && rideSec() >= 180
        val byDose = warnAt != null && dose.dose >= warnAt
        if ((byForecast || byDose) && onsetDose == null && warnedSec == null) {
            warnedSec = rideSec()
            postWarnNotification(fc)
        }
        gaugeLine = when {
            c == Ctx.WALKING || c == Ctx.STILL -> T.r("${c.label}, 게이지 멈춤", "${c.label}, gauge paused")
            fc != null && onsetDose == null -> T.r("예보 ${fc.level.label}", "Forecast: ${fc.level.label}") +
                (fc.minutesToSoon?.let { m -> if (m == 0) T.r(", 쉬어 가요", ", take a break") else if (fc.level != Forecast.Level.SOON) T.r(", 약 ${m}분 뒤 불편 예상", ", sick in about $m min") else "" } ?: "") +
                (if (fc.learning) T.r(", 배우는 중", ", learning") else T.r(", 추정", ", estimate"))
            else -> OnsetModel.gaugeText(dose.dose, profile, warnAt?.takeIf { warnedSec == null && onsetDose == null }?.let { dose.secondsTo(it) })
                .let { if (onsetDose != null) T.r("$it, 불편 기록됨", "$it, sickness logged") else it }
                .let { if (c.vehicle) "${c.label}, $it" else it }
        }
        magRate.roll(now); CueDiagnostics.magPerSec = magRate.perSec
        if (now - lastGaugeNotifyMs >= 15_000L) {
            lastGaugeNotifyMs = now
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.notify(NOTIF_ID, buildNotification()) }
        }
        if (now - lastDoseSaveMs >= 60_000L) {
            lastDoseSaveMs = now
            saveDose()
            saveAi()
        }
    }

    /** v0.8.0 예보·맞춤 학습 기록(항상 기기 안 — 연구 참여와 별개). 1분 미만 탑승은 남기지 않는다. */
    private fun saveAi() {
        if (sessionId.isEmpty() || (tracker.minutes.isEmpty() && onsetDose == null)) return
        runCatching {
            val st = Ai.store(this)
            val r = RideRecord(
                id = sessionId, startMs = sessionStartMs, startHour = tracker.startHour, endMin = (rideSec() / 60).toInt(),
                onsetMin = onsetSec?.div(60.0), quick = null, signals = tracker.signals.toList(),
                // 우리 점이 없던 탑승(연구 '점 숨김'·시스템 점)은 어느 완화법으로도 세지 않는다(레드팀 ML H3).
                remedy = if (!showCues) Remedy.NONE_ID else remedy.id, chosenByBandit = chosenByBandit,
                minutes = tracker.minutes.toList(), warnedMin = warnedSec?.div(60.0),
            )
            st.upsert(st.readAll().firstOrNull { it.id == r.id }?.quick?.let { q -> r.copy(quick = q) } ?: r)
        }
    }

    /** 사용자 정정 '지금 ○○예요': 이번 탑승의 탈것을 고정하고, 최근 창들을 개인 보정 기억에 더한다. */
    private fun correctContext(c: Ctx) {
        val windows = ctxDet.correct(c)
        runCatching {
            val st = PersonalContextStore(java.io.File(filesDir, PersonalContextStore.FILE_NAME))
            st.add(windows, c)
            ctxDet.personal = st.load()
        }
        diag("사용자 정정: 지금 ${c.label} (창 ${windows.size}개 기억)")
        onContextWindow()
        lastGaugeNotifyMs = 0L
    }

    /** '속 불편해요': 이번 탑승의 첫 번째만 시작점으로 기록한다(두 번째부터는 무시 — 시작점은 하나). */
    private fun markOnset() {
        onsetMarked = true
        if (onsetDose == null) {
            onsetDose = dose.dose
            onsetSec = rideSec()
            saveDose()
            saveAi()
        }
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(WARN_NOTIF_ID) }
        lastGaugeNotifyMs = 0L
        doseTick(SystemClock.elapsedRealtime())
    }

    /** 패턴 기록(항상 — 연구 기록과 별개). 30초 미만이고 불편 기록도 없으면 남기지 않는다. */
    private fun saveDose() {
        if (sessionId.isEmpty() || (dose.measuredSec < 30.0 && onsetDose == null)) return
        runCatching {
            DoseHistory(this).append(OnsetModel.Ride(
                id = sessionId, startMs = sessionStartMs, measuredSec = dose.measuredSec, dose = dose.dose,
                onsetDose = onsetDose, onsetSec = onsetSec, warnDose = profile.warnDose, warnedSec = warnedSec,
            ))
        }
    }

    private fun postWarnNotification(fc: Forecast.Now? = null) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(WARN_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(WARN_CHANNEL_ID, T.r("멀미 미리 알림", "Motion sickness warnings"), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = T.r("불편해지기 전에 알려 줘요(추정)", "Warns you before you start to feel sick (estimate)")
                    setShowBadge(false)
                }
            )
        }
        val tag = if (fc != null && fc.learning) T.r("배우는 중", "learning") else T.r("추정", "estimate")
        val text = T.r("2~3분 동안 앞쪽 바깥을 보세요($tag)", "Look ahead out the window for 2 to 3 min ($tag)")
        val big = "$text\n" + (fc?.reason?.let { T.r("이유: $it", "Why: $it") } ?: T.r("평소 불편해지던 때예요", "This is when you usually start to feel sick"))
        val n = Notification.Builder(this, WARN_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(T.r("곧 불편할 수 있어요", "You may feel sick soon"))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(big))
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L)
            .setContentIntent(breathIntent(5, onset = false, fromWarning = true))
            .addAction(Notification.Action.Builder(null, T.r("호흡하기", "Breathe"), breathIntent(5, onset = false, fromWarning = true)).build())
            .addAction(Notification.Action.Builder(null, T.r("불편할 때 누르기", "I feel sick"), breathIntent(6, onset = true)).build())
            .build()
        runCatching { nm.notify(WARN_NOTIF_ID, n) }
    }

    private fun breathIntent(req: Int, onset: Boolean, fromWarning: Boolean = false): PendingIntent = PendingIntent.getActivity(
        this, req,
        Intent(this, io.github.manaofacsha.ridedots.ui.BreathActivity::class.java)
            .putExtra(io.github.manaofacsha.ridedots.ui.BreathActivity.EXTRA_ONSET, onset)
            // 미리 알림에서 연 호흡 도우미는 '불편 단서'로 세지 않는다(예보가 자기 라벨을 만드는 순환 방지 — 레드팀 ML H1)
            .putExtra(io.github.manaofacsha.ridedots.ui.BreathActivity.EXTRA_FROM_WARNING, fromWarning)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun onFrameRecovered(now: Long) {
        diag("센서 다시 들어옴(회복)${if (altSensorDelay) " · 2단계 다른 속도로 회복" else ""}")
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.cancel(PROBLEM_NOTIF_ID) }
        // 다시 켜서 살아난 것도 알려 준다(10분에 한 번까지 — 알림 폭탄 방지).
        if (now - lastRecoveredNoticeMs > 10 * 60_000L) {
            lastRecoveredNoticeMs = now
            postProblemNotification(T.r("센서를 다시 켰어요", "Sensors restarted"), T.r("잠깐 멈췄다가 다시 움직여요", "They paused for a moment and are working again"))
            lastProblem = null
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (!running) return
            when (i?.action) {
                Intent.ACTION_SCREEN_OFF -> onScreenOff("SCREEN_OFF")
                Intent.ACTION_SCREEN_ON -> onWake("SCREEN_ON")
                Intent.ACTION_USER_PRESENT -> onWake("USER_PRESENT(잠금 해제)")
            }
        }
    }

    private fun defaultDisplayState(): Int = runCatching {
        getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)?.state
    }.getOrNull() ?: Display.STATE_UNKNOWN

    private fun isOnState(st: Int) = st == Display.STATE_ON || st == Display.STATE_VR || st == Display.STATE_UNKNOWN

    /**
     * v0.6.2: 화면 상태 신호 세 갈래(디스플레이 STATE_ON · SCREEN_ON/OFF 방송 · USER_PRESENT)를 모두 받는다.
     * 1초 타이머는 보조(긴 화면 꺼짐 뒤 깨어날 때 늦을 수 있다).
     */
    private fun registerScreenSignals() {
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
        })
        lastDisplayState = defaultDisplayState()
        val dm = getSystemService(DisplayManager::class.java) ?: return
        val l = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) {
                if (!running || displayId != Display.DEFAULT_DISPLAY) return
                val st = defaultDisplayState()
                // 주사율 변경 등으로도 불리므로 '상태'가 바뀐 경우만 본다.
                if (st == lastDisplayState) return
                lastDisplayState = st
                if (isOnState(st)) onWake("디스플레이 켜짐") else onScreenOff("디스플레이 상태 $st")
            }
        }
        runCatching { dm.registerDisplayListener(l, handler); displayListener = l }
    }

    private fun unregisterScreenSignals() {
        runCatching { unregisterReceiver(screenReceiver) }
        displayListener?.let { l -> runCatching { getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(l) } }
        displayListener = null
    }

    private fun onScreenOff(source: String) {
        if (!running) return
        if (!screenOn) { diag("신호 $source (이미 꺼짐)"); return }
        val now = SystemClock.elapsedRealtime()
        // 화면이 꺼져 있는 동안은 센서를 멈춘다(배터리 절약, 통계에서 제외).
        screenOn = false
        screenOffSinceMs = now
        planner.onScreenOff()
        sensors.unregisterListener(this)
        diag("화면 꺼짐 ← $source · 센서 해제")
    }

    /**
     * 화면 켜짐(어느 신호든 먼저 온 것). 센서 재등록 + 점 창 다시 만들기 + 필터 초기화(중복 신호는 1.5초 안이면 한 번만).
     * 긴 화면 꺼짐 뒤 옛 창이 다시 그려지지 않거나 센서가 안 붙는 경우를 함께 막는다(docs/REDTEAM.md v0.6.2).
     */
    private fun onWake(source: String) {
        if (!running) return
        val now = SystemClock.elapsedRealtime()
        val wasOff = !screenOn
        if (wasOff) {
            screenOn = true
            screenOffTotalMs += now - screenOffSinceMs
        }
        val acts = planner.onWake(now)
        if (acts.isEmpty()) { diag("신호 $source (방금 처리함)"); return }
        diag("화면 켜짐 ← $source${if (wasOff) " · 꺼져 있던 시간 ${(now - screenOffSinceMs) / 1000}초" else " · (이미 켜짐으로 알던 상태)"} → 센서 재등록·점 창 다시 만들기·필터 초기화")
        recoverAll(now)
    }

    /** 필터 초기화 + 센서 재등록 + 점 창 다시 만들기. 보임 상태(자동 숨김 시계)는 유지. */
    private fun recoverAll(now: Long) {
        processor.reset(); gravity = null; horizon.reset()
        lastFrameAtMs = Long.MIN_VALUE
        altSensorDelay = false
        sensors.unregisterListener(this)
        val ok = registerSensors()
        if (!ok) diag("센서 등록 실패")
        watchdog.arm(now)
        recreateWindows()
    }

    /** 점 창을 떼고 새로 붙인다(remove → add). 점 숨김 탑승이면 창이 없으므로 아무것도 안 한다. */
    private fun recreateWindows() {
        if (!overlayOk || !showCues) return
        if (!Settings.canDrawOverlays(this) || !addOverlay()) {
            diag("점 창 다시 만들기 실패")
            postProblemNotification(T.r("점이 꺼졌어요", "Dots turned off"), T.r("'다른 앱 위에 표시'를 확인해 주세요", "Check \"Display over other apps\""))
            stopEverything("overlay_lost")
        }
    }

    /** 알림 '누르면 다시 시작': 앱 화면을 열지 않고 서비스 안에서 센서·점 창을 새로 붙인다(탑승 기록은 이어서). */
    private fun manualRestart() {
        val now = SystemClock.elapsedRealtime()
        diag("알림 '다시 시작' 누름 → 센서·점 창 새로 붙임")
        runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(PROBLEM_NOTIF_ID) }
        lastProblem = null
        planner.onManualRestart(now)
        if (!screenOn) { screenOn = true; screenOffTotalMs += now - screenOffSinceMs }
        recoverAll(now)
        pipeline.autoHide.poke(now)
    }

    private fun diag(text: String) {
        CueDiagnostics.log.add(SystemClock.elapsedRealtime(), System.currentTimeMillis(), text)
    }

    /** API 30+ 는 오버레이 전용 창 컨텍스트를 써야 접이식 화면 전환 등에서 밀도·회전이 맞다. */
    private fun overlayContext(): Context {
        if (Build.VERSION.SDK_INT >= 30) {
            val dm = getSystemService(DisplayManager::class.java)
            val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
            if (display != null) {
                return createDisplayContext(display)
                    .createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            }
        }
        return this
    }

    /** 좌우 가장자리 띠 창 두 개를 붙인다. 하나라도 실패하면 false. */
    private fun addOverlay(): Boolean {
        removeOverlay()
        val ctx = overlayContext()
        val manager = ctx.getSystemService(WINDOW_SERVICE) as WindowManager
        wm = manager
        val density = ctx.resources.displayMetrics.density
        overlayDensityDpi = ctx.resources.configuration.densityDpi
        // v0.13.0 화면 크기에 맞춘 배치: 큰 화면(가장 짧은 변 ≥ 600dp)은 위·아래 테두리에도 점, 점·이동 폭 1.25배(CueLayout).
        overlaySw = ctx.resources.configuration.smallestScreenWidthDp
        xrMode = io.github.manaofacsha.ridedots.ui.Xr.isXr(ctx)
        val plan = layoutPlan(overlaySw)
        cueLayoutNow = plan
        if (xrMode) return addXrOverlay(ctx, manager, plan)
        val widthPx = (DotsOverlayView.STRIP_WIDTH_DP * plan.scale * density).toInt()
        for (edge in plan.edges) {
            val band = edge == io.github.manaofacsha.ridedots.ui.CueLayout.Edge.TOP || edge == io.github.manaofacsha.ridedots.ui.CueLayout.Edge.BOTTOM
            val right = edge == io.github.manaofacsha.ridedots.ui.CueLayout.Edge.RIGHT
            val v = DotsOverlayView(ctx, edge)
            v.scale = plan.scale
            if (band) v.cornerSkipPx = widthPx.toFloat()
            v.onDrawn = { onOverlayDrawn() }
            var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (Build.VERSION.SDK_INT < 30) flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            val lp = WindowManager.LayoutParams(
                if (band) WindowManager.LayoutParams.MATCH_PARENT else widthPx,
                if (band) widthPx else WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT,
            )
            lp.gravity = when (edge) {
                io.github.manaofacsha.ridedots.ui.CueLayout.Edge.TOP -> Gravity.TOP or Gravity.LEFT
                io.github.manaofacsha.ridedots.ui.CueLayout.Edge.BOTTOM -> Gravity.BOTTOM or Gravity.LEFT
                else -> Gravity.TOP or (if (right) Gravity.RIGHT else Gravity.LEFT)
            }
            // 안드로이드 12+ 는 불투명도 0.8 을 넘는 오버레이 아래로는 터치를 넘기지 않는다.
            lp.alpha = alphaFor(prefs.opacityPct)
            if (Build.VERSION.SDK_INT >= 30) {
                // 상태바·내비게이션바·카메라 구멍을 피해서 배치(가로 화면에서 점이 내비바 밑에 숨지 않게).
                lp.fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            }
            lp.title = "RideDots-${edge.tag}"
            try {
                manager.addView(v, lp)
                overlays += v
            } catch (e: Exception) {
                removeOverlay()
                return false
            }
        }
        applySettings()
        diag("점 배치: ${plan.edges.joinToString("") { it.tag }} · 크기 ×${plan.scale} (가장 짧은 변 ${overlaySw}dp)")
        return true
    }

    private var overlaySw = 0

    /** XR 은 좌우만(위·아래 가로 줄이 앱 창을 가로질렀다), 폰·태블릿은 기존 규칙 그대로. */
    private fun layoutPlan(sw: Int): io.github.manaofacsha.ridedots.ui.CueLayout.Plan =
        if (xrMode) io.github.manaofacsha.ridedots.ui.CueLayout.planXr()
        else io.github.manaofacsha.ridedots.ui.CueLayout.plan(sw, prefs.frameDots)

    /** XR: 화면 전체 크기의 투명 창 하나(터치 통과, 불투명도 0.8 이하)에 좌우 가장자리 점과 실험 수평선을 그린다. */
    private fun addXrOverlay(ctx: Context, manager: WindowManager, plan: io.github.manaofacsha.ridedots.ui.CueLayout.Plan): Boolean {
        val v = io.github.manaofacsha.ridedots.ui.XrCueView(ctx)
        v.scale = plan.scale
        v.onDrawn = { onOverlayDrawn() }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.LEFT
        lp.alpha = alphaFor(prefs.opacityPct)
        if (Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
        lp.title = "RideDots-XR"
        try {
            manager.addView(v, lp)
            overlays += v
        } catch (e: Exception) {
            removeOverlay()
            return false
        }
        v.setPanel(xrPanel)
        applySettings()
        diag("점 배치(XR): 창 하나 · 위·아래 가장자리 · 크기 ×${plan.scale}")
        return true
    }

    private fun onOverlayDrawn() {
        drawRate.tick(SystemClock.elapsedRealtime())
        if (planner.onDraw()) {
            diag("그리기 다시 됨(회복)")
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(PROBLEM_NOTIF_ID) }
            lastProblem = null
        }
    }

    private fun removeOverlay() {
        overlays.forEach { v -> runCatching { wm?.removeView(v) } }
        overlays.clear()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 접이식 기기 안/바깥 화면 전환 등으로 밀도가 바뀌면 띠 창을 다시 만든다.
        // v0.13.0: 펼치기·접기로 화면 크기 등급이 바뀌어도(같은 밀도라도) 배치(좌우/네 변)를 다시 정한다.
        if (running && overlays.isNotEmpty() && (newConfig.densityDpi != overlayDensityDpi ||
                layoutPlan(newConfig.smallestScreenWidthDp) != cueLayoutNow)) {
            if (!addOverlay()) stopEverything("overlay_lost")
        }
    }

    private fun alphaFor(pct: Int) = (pct / 100f).coerceIn(0.2f, 0.8f)

    /** 창 불투명도: 설정값 + (밤·터널에 맞추기) 바깥이 안 보일수록 최대 +[VIS_OPACITY_BOOST_PCT]%p. 0.8 상한(터치 통과 조건)은 그대로. */
    private fun overlayAlpha(): Float = alphaFor(prefs.opacityPct + if (visPref) (VIS_OPACITY_BOOST_PCT * vis.factor).toInt() else 0)

    // ---- v0.17.0 '이번 주행 기록하기'(기본 꺼짐): 센서 값을 이 폰 안 파일에만 적는다(RideRecorder) ----
    private var recPref = false
    private val recorder by lazy { io.github.manaofacsha.ridedots.research.RideRecorder(java.io.File(filesDir, io.github.manaofacsha.ridedots.research.RideRecorder.DIR)) }

    private fun updateRecording() {
        if (running && recPref && !recorder.active) {
            val f = recorder.start(SystemClock.elapsedRealtime(), System.currentTimeMillis())
            recordingFile = f?.name
            recordingSinceMs = System.currentTimeMillis()
            diag(if (f != null) "주행 기록 시작 · ${f.name}" else "주행 기록 시작 실패")
        } else if ((!running || !recPref) && recorder.active) stopRecording()
        updateVisibilitySensors()
    }

    private fun stopRecording() {
        if (!recorder.active) return
        recorder.stop()
        diag("주행 기록 끝 · ${recorder.file?.name} · ${recorder.rows}줄")
        recordingFile = null
    }

    private fun updateVisibilitySensors() {
        if (!running) return
        val want = visPref || recPref
        if (want && !visSensorsOn) {
            val light = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
            val prox = sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)
            light?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            prox?.let { proxMax = it.maximumRange; sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            visSensorsOn = true
            diag("빛·근접 센서 켬(밤·터널 $visPref · 주행 기록 $recPref · 빛 센서 ${light != null}, 근접 센서 ${prox != null})")
        } else if (!want && visSensorsOn) {
            sensors.getDefaultSensor(Sensor.TYPE_LIGHT)?.let { sensors.unregisterListener(this, it) }
            sensors.getDefaultSensor(Sensor.TYPE_PROXIMITY)?.let { sensors.unregisterListener(this, it) }
            visSensorsOn = false
        }
    }

    private fun clockNow(): Long =
        if (debugClockEpochMs != Long.MIN_VALUE) debugClockEpochMs + (SystemClock.elapsedRealtime() - debugClockSetAtMs) else System.currentTimeMillis()

    /** 디버그 빌드 전용: 센서 재생이 '지금 시각'을 바꾼다(밤 구간 시험). epochMs = Long.MIN_VALUE 면 실제 시계로. */
    fun debugSetClock(epochMs: Long) {
        if (!io.github.manaofacsha.ridedots.BuildConfig.DEBUG) return
        debugClockEpochMs = epochMs; debugClockSetAtMs = SystemClock.elapsedRealtime()
    }

    /** 0.1초마다(가속 샘플에서): 바깥 보임 정도를 갱신하고 점 색·창 불투명도에 천천히 반영(값 자체가 수 초~수십 초에 걸쳐 바뀐다). */
    private fun visibilityTick(now: Long) {
        if (!visPref || now - lastVisUpdateMs < 100) return
        lastVisUpdateMs = now
        vis.update(clockNow(), java.util.TimeZone.getDefault(), now)
        for (v in overlays) v.lowVis = vis.factor
        val a = overlayAlpha()
        if (kotlin.math.abs(a - appliedAlpha) >= 0.01f) {
            appliedAlpha = a
            for (v in overlays) {
                val lp = v.layoutParams as? WindowManager.LayoutParams ?: continue
                lp.alpha = a; runCatching { wm?.updateViewLayout(v, lp) }
            }
        }
        CueDiagnostics.visibility = vis.factor
        if (io.github.manaofacsha.ridedots.BuildConfig.DEBUG && now - lastVisLogMs >= 1000) {
            lastVisLogMs = now
            android.util.Log.i("RideDotsVis", "t=$now factor=%.3f night=%.3f tunnel=${vis.tunnel} lux=%.1f base=%.1f conf=%.2f covered=${vis.covered} alpha=%.2f".format(
                vis.factor, vis.night, vis.lux, vis.baselineLux, vis.lightConfidence, a))
        }
    }

    private fun applySettings() {
        // v0.6.0: 기차·배로 인식되면 '기차·배' 프리셋의 움직임 값(민감도·부드러움·수평선)만 잠시 쓴다. 저장된 설정은 그대로.
        val tb = if (ctxOverride) Presets.byId("trainboat") else null
        val gainX = when (remedyNow) { Remedy.GAIN_LOW -> io.github.manaofacsha.ridedots.ai.Bandit.GAIN_LOW_X; Remedy.GAIN_HIGH -> io.github.manaofacsha.ridedots.ai.Bandit.GAIN_HIGH_X; else -> 1f }
        processor.sensitivity = (tb?.sensitivityPct ?: prefs.sensitivityPct) / 100f * gainX
        processor.cutoffHz = (tb?.cutoffDeciHz ?: prefs.cutoffDeciHz) / 10f
        autoHidePref = prefs.autoHide
        pipeline.autoHideEnabled = autoHidePref
        // v0.6.1: 수평선은 사용자가 직접 켰을 때만. 자동 인식이 승용차를 기차·배로 오인해 수평선이 뜬 사례(회장 제보 2026-12-01).
        horizonPref = remedyHorizon ?: prefs.horizon
        // 2026-12-17 실험 수평선: XR 은 XrCueView 의 지구 고정 긴 선, 폰은 기존 좌우 띠 수평선을 켠다(꺼져 있으면 폰 동작 그대로).
        horizonLinePref = prefs.horizonLine && xrMode
        if (prefs.horizonLine && !xrMode) horizonPref = true
        val stWas = seeThroughPref
        seeThroughPref = prefs.seeThrough
        visPref = prefs.visibilityAdapt
        recPref = prefs.rideRecord
        updateRecording()
        updateVisibilitySensors()
        if (!visPref) { vis.reset(); CueDiagnostics.visibility = -1f; for (v in overlays) v.lowVis = 0f }
        if (stWas && !seeThroughPref) { seeThrough.reset(); publishSeeThrough(0f, false) }
        val depth = remedyDepth ?: prefs.depthDots
        for (v in overlays) {
            v.dotSizeDp = prefs.dotSizeDp
            v.dotCount = prefs.dotCount
            v.depth = depth
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: continue
            val a = overlayAlpha()
            appliedAlpha = a
            if (lp.alpha != a) {
                lp.alpha = a
                runCatching { wm?.updateViewLayout(v, lp) }
            }
        }
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        if (key == Prefs.K_FRAME_DOTS && running && overlays.isNotEmpty()) {
            if (!addOverlay()) stopEverything("overlay_lost")
            return
        }
        if (key == Prefs.K_VIS_ADAPT) { if (running) settingsChanged = true; applySettings(); return }
        if (key == Prefs.K_RIDE_RECORD || key == Prefs.K_HORIZON_LINE || key == Prefs.K_SEE_THROUGH) { applySettings(); return }
        if (key == null || key in Prefs.VISUAL_KEYS) {
            if (running) settingsChanged = true
            applySettings()
        }
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int =
        overlays.firstOrNull()?.display?.rotation
            ?: (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay?.rotation ?: 0

    override fun onSensorChanged(e: SensorEvent) {
        if (replayActive && e.sensor.type != Sensor.TYPE_MAGNETIC_FIELD) return
        // 빛·근접 센서는 값이 1개뿐이다(values.size == 1) — 없는 칸은 0 으로(2026-12-17 에뮬레이터에서 실제로 죽었던 자리).
        val v = e.values
        onSample(e.sensor.type, v[0], if (v.size > 1) v[1] else 0f, if (v.size > 2) v[2] else 0f, e.timestamp)
    }

    /**
     * 디버그 빌드 전용: 기록된 센서 값을 계산 경로에 그대로 넣는다(차 없이 에뮬레이터에서 시험, debug/SensorReplay.kt).
     * 릴리스 빌드에서는 BuildConfig.DEBUG=false 라 아무것도 하지 않고, R8 이 본문을 지운다.
     */
    fun debugInject(type: Int, x: Float, y: Float, z: Float, timestampNs: Long) {
        if (!io.github.manaofacsha.ridedots.BuildConfig.DEBUG || !running) return
        onSample(type, x, y, z, timestampNs)
    }

    fun debugSetReplay(active: Boolean) {
        if (!io.github.manaofacsha.ridedots.BuildConfig.DEBUG) return
        replayActive = active
        gravity = null; pipeline.resetFilters(); horizon.reset(); horizonLine.reset(); seeThrough.reset()
        vis.reset() // 재생 시작·끝은 시각·밝기가 끊기는 지점이라 부드럽게 잇지 않고 새로 시작
        diag("디버그 센서 재생 ${if (active) "시작" else "끝"}")
    }

    private fun onSample(type: Int, v0: Float, v1: Float, v2: Float, timestampNs: Long) {
        val linear: Vec3
        val grav: Vec3
        val now = SystemClock.elapsedRealtime()
        when (type) {
            Sensor.TYPE_GYROSCOPE -> {
                val (x, y, z) = Triple(v0, v1, v2)
                val rate = sqrt(x * x + y * y + z * z)
                lastGyroRate = rate
                if (recPref) recorder.onGyro(x, y, z)
                pipeline.onGyro(rate, now)
                gyroRate.tick(now)
                CueDiagnostics.gyroRate = rate
                return
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                val (x, y, z) = Triple(v0, v1, v2)
                // 폰을 손으로 돌리는 중에는 보정 오차로 세기가 출렁일 수 있어 넣지 않는다.
                if (!pipeline.last.handHold) ctxDet.onMag(sqrt(x * x + y * y + z * z), rotating = CueDiagnostics.gyroRate > io.github.manaofacsha.ridedots.context.ContextRules.ROT_RATE)
                magRate.tick(now)
                return
            }
            // v0.16.0 빛·근접 센서는 값이 1개뿐(values[1] 을 읽으면 죽는다 — XR 시제품에서 실제로 재현). values[0] 만 쓴다.
            Sensor.TYPE_LIGHT -> {
                if (recPref) recorder.onLight(v0)
                if (visPref && vis.onLight(v0, timestampNs, now)) {
                    diag("터널(급히 어두워짐) ${if (vis.tunnel) "시작" else "끝"} · %.0f lux (기준 %.0f)".format(vis.lux, vis.baselineLux))
                    android.util.Log.i("RideDotsVis", "TUNNEL_${if (vis.tunnel) "ON" else "OFF"} t=$now lux=${vis.lux} base=${vis.baselineLux}")
                }
                return
            }
            Sensor.TYPE_PROXIMITY -> {
                if (recPref) recorder.onProximity(v0 < proxMax)
                if (visPref) vis.onProximity(v0 < proxMax)
                return
            }
            Sensor.TYPE_GRAVITY -> {
                gravity = Vec3(v0, v1, v2)
                gravityRate.tick(now)
                return
            }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                accelRate.tick(now)
                grav = gravity ?: return
                linear = Vec3(v0, v1, v2)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                accelRate.tick(now)
                val raw = Vec3(v0, v1, v2)
                val dt = if (lastFallbackNs == 0L) 0f else ((timestampNs - lastFallbackNs) / 1e9f).coerceIn(0f, 0.5f)
                lastFallbackNs = timestampNs
                grav = fallbackGravity.update(raw, dt)
                linear = raw - grav
            }
            else -> return
        }
        // 감시견은 '점 계산이 실제로 된 샘플'을 센다(중력이 안 와서 계산을 못 하는 경우도 멈춤으로 잡힌다).
        lastFrameAtMs = now
        if (watchdog.onEvent(now) == SensorWatchdog.Action.RECOVERED) onFrameRecovered(now)
        pipeline.testUntilMs = motionTestUntilMs
        val rotation = displayRotation()
        val f = pipeline.onAccel(linear, grav, rotation, timestampNs, now)
        if (recPref && recorder.active && !recorder.onAccel(now, System.currentTimeMillis(), linear, grav, rotation)) {
            diag("주행 기록 멈춤(최대 3시간 또는 쓰기 실패) · ${recorder.rows}줄")
            recordingFile = null
        }
        checkPosture(grav, f.handHold, now)
        if (horizonPref) horizon.update(grav, rotation, timestampNs)
        val showHorizon = horizonPref && horizon.valid
        if (horizonLinePref) horizonLine.update(grav, rotation, timestampNs)
        val showLine = horizonLinePref && horizonLine.valid
        for (v in overlays) {
            v.setOffset(f.offX, f.offY)
            v.setHorizon(showHorizon, horizon.roll, horizon.pitchDev)
            if (v is io.github.manaofacsha.ridedots.ui.XrCueView) v.setHorizonLine(showLine, horizonLine.roll, horizonLine.pitchAbs)
            v.setFade(f.fade)
        }
        visibilityTick(now)
        if (seeThroughPref) {
            val ra = processor.lastRide
            if (seeThrough.update(ra.lateral, ra.longitudinal, lastGyroRate, timestampNs, now)) {
                diag("자동 투명화 ${if (seeThrough.active) "켬" else "끔"} #${seeThrough.triggerCount} (좌우 %.1f · 앞뒤 %.1f m/s² · 회전 %.2f rad/s)".format(seeThrough.lat, seeThrough.lon, seeThrough.yaw))
                android.util.Log.i("RideDotsSeeThrough", "${if (seeThrough.active) "TRIGGER_ON" else "TRIGGER_OFF"} n=${seeThrough.triggerCount} t=$now lat=${seeThrough.lat} lon=${seeThrough.lon} yaw=${seeThrough.yaw}")
            }
            // 밤·터널에는 투명화를 줄인다: 어두우면 바깥이 보이지 않아 투명화가 줄 정보가 없고, 대신 점·수평선에 기댄다.
            val damp = if (visPref) 1f - SEE_THROUGH_NIGHT_DAMP * vis.factor else 1f
            publishSeeThrough(seeThrough.level * damp, seeThrough.active)
        }
        if (io.github.manaofacsha.ridedots.BuildConfig.DEBUG && (replayActive || visPref || seeThroughPref || horizonLinePref)) {
            val txt = "debug · see-through %.2f (#%d) · vis %.2f night %.2f tunnel %s lux %.0f · roll %.1f° pitch %.1f°".format(
                seeThroughLevel, seeThrough.triggerCount, vis.factor, vis.night, vis.tunnel, if (vis.lux.isNaN()) -1f else vis.lux,
                Math.toDegrees(horizonLine.roll.toDouble()), Math.toDegrees(horizonLine.pitchAbs.toDouble()))
            for (v in overlays) if (v is io.github.manaofacsha.ridedots.ui.XrCueView) v.debugText = txt
        }
        // v0.6.0 상황 인식: 위아래 가속(선형 가속의 중력 방향 성분) + 느린 수평 가속 + 기울기
        val gn = sqrt(grav.x * grav.x + grav.y * grav.y + grav.z * grav.z)
        if (gn > 1f) {
            val ux = grav.x / gn; val uy = grav.y / gn; val uz = grav.z / gn
            val vertical = linear.x * ux + linear.y * uy + linear.z * uz
            ctxDet.onAccel(vertical, f.accel, ux, uy, uz, f.handHold || f.testing, timestampNs)?.let { onContextWindow() }
        }
        // 게이지는 탈것에 타고 있을 때만 쌓는다(걷기·멈춤 = 차 밖일 수 있음). 처음 1분(확인 중)은 일단 쌓는다.
        val countDose = ctxDet.stable.vehicle || ctxDet.stable == Ctx.UNKNOWN
        if (!f.handHold && !f.testing) {
            stats.add(f.accel, overlayOk && f.visible)
            val ra = processor.lastRide
            if (countDose) dose.add(ra.lateral, ra.longitudinal, timestampNs) else dose.skip(timestampNs)
            if (countDose) rmetrics.add(ra.lateral, ra.longitudinal, timestampNs) else rmetrics.skip(timestampNs)
        } else { dose.skip(timestampNs); rmetrics.skip(timestampNs) }
        rmetrics.addGravity(grav.x, grav.y, grav.z, timestampNs)
        val d = CueDiagnostics
        d.accel = f.accel; d.offX = f.offX; d.offY = f.offY; d.handHold = f.handHold; d.handMoving = f.handMoving
        d.fade = f.fade; d.active = f.active; d.resting = f.resting; d.testing = f.testing
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun snapshot(endReason: String): SessionLog.Session {
        val end = System.currentTimeMillis()
        val offMs = screenOffTotalMs + if (!screenOn) SystemClock.elapsedRealtime() - screenOffSinceMs else 0L
        return SessionLog.Session(
            id = sessionId, startMs = sessionStartMs, endMs = end,
            condition = when {
                systemMode -> "cues_system"
                !showCues -> "cues_off"
                overlayOk -> "cues_on"
                else -> "cues_failed"
            },
            assignment = assignment, scheduleIndex = scheduleIndex, overlayOk = overlayOk,
            preset = if (settingsChanged) prefs.currentPresetId() else presetAtStart,
            dotSizeDp = startDotSize, dotCount = startDotCount,
            opacityPct = startOpacity, sensitivityPct = startSens,
            autoHide = startAutoHide, cutoffHz = startCutoff, horizon = startHorizon,
            settingsChanged = settingsChanged,
            sensorSource = if (useFallback) "accel_fallback" else "linear+gravity",
            gyroGuard = hasGyro,
            sensorStalls = watchdog.stalls, sensorFailures = watchdog.failures, sensorRecoveries = watchdog.recoveries,
            samples = stats.samples, meanAcc = stats.mean, p95Acc = stats.percentile(0.95f),
            maxAcc = stats.max, movingFraction = stats.movingFraction, visibleFraction = stats.visibleFraction,
            screenOffSec = offMs / 1000,
            endReason = endReason,
            appVersion = BuildConfig.VERSION_NAME,
            dose = dose.dose, doseMeasuredSec = dose.measuredSec.toLong(),
            onsetDose = onsetDose, onsetSec = onsetSec?.toLong(), warnedSec = warnedSec?.toLong(),
            ctxSec = ctxDet.secondsBy.mapKeys { it.key.name }.mapValues { it.value.toLong() },
            msdvLat = rmetrics.msdvLat, msdvLon = rmetrics.msdvLon,
            lowFreqEnergy = rmetrics.lowFreqEnergy, pitchMedDeg = rmetrics.pitchMedian,
            weakScore = aiSnap?.let { s -> tracker.signals.maxOfOrNull { s.weight(it.type) } ?: 0.0 },
            firstWeakSec = tracker.signals.minOfOrNull { it.minute }?.let { it * 60L },
            dotStyle = if (!showCues) "" else if (remedyDepth ?: prefs.depthDots) "depth" else "uniform",
            remedy = if (systemMode) "" else remedy.id,
            longestUseSec = tracker.longestUseSec.toLong(),
            stoppedInVehicle = endReason == "user" && ctxDet.stable.vehicle,
            autoAdjustedSec = (autoAdjustedMs + if (ctxOverride) SystemClock.elapsedRealtime() - overrideSinceMs else 0L) / 1000,
        )
    }

    /** 1분마다 진행 중 탑승을 중간 저장(제조사 배터리 관리 등으로 앱이 강제 종료돼도 기록이 남게). */
    private fun checkpoint() {
        prefs.openSessionRow = SessionLog.toLine(snapshot("interrupted").toRow())
    }

    private fun stopEverything(endReason: String) {
        if (running) {
            prefs.wasRunning = false // v0.15.0 사용자가 끈 것(시스템이 다시 살리지 않게)
            running = false
            handler.removeCallbacks(tick)
            motionTestUntilMs = Long.MIN_VALUE
            sensors.unregisterListener(this)
            unregisterScreenSignals()
            stopRecording()
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            diag("정지($endReason)")
            if (endReason == "user") tracker.onUserStop(rideSec(), ctxDet.stable)
            saveDose()
            saveAi()
            Ai.invalidate()
            val asked = maybeAskQuick()
            if (research) saveSession(endReason, asked)
            forecastNow = null; remedyNow = null
            gaugeLine = null
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(WARN_NOTIF_ID) }
            runCatching { (getSystemService(NOTIFICATION_SERVICE) as NotificationManager).cancel(GOTOFF_NOTIF_ID) }
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        notifyStateChanged()
        // 점 표시 중에 미뤄 둔 업데이트가 있으면 알림으로 알려 준다.
        io.github.manaofacsha.ridedots.update.Updater.onCueStopped(this)
    }

    /**
     * v0.8.0 설문 최소화: 긴 설문 대신, 가끔(기본 5번에 1번, 끌 수 있음) 알림에서 이모지 한 번만 묻는다.
     * 5분 넘게 탄 탑승만. 반환: 물었는지.
     */
    private fun maybeAskQuick(): Boolean {
        if (sessionId.isEmpty() || rideSec() < QUICK_MIN_SEC) return false
        val n = prefs.nextRideNumber()
        // v0.9.0: '탑승 후 짧은 질문 받기'가 꺼져 있으면(기본) 묻지 않는다.
        val every = prefs.effectiveQuickEvery
        if (every == 0 || n % every != 0) return false
        QuickFeel.post(this, sessionId)
        return true
    }

    private fun saveSession(endReason: String, quickAsked: Boolean) {
        val s = snapshot(endReason)
        prefs.openSessionRow = null
        // 30초 미만: 실수로 켠 것일 수 있어 설문은 묻지 않지만, 배정이 몰래 빠지지 않도록 end_reason=short 로 남긴다(v0.2.2).
        if (s.endMs - s.startMs < 30_000) {
            val row = s.copy(endReason = "short").toRow()
            SessionLog(this).append(s.copy(endReason = "short"))
            // 짧은 탑승은 설문이 없으니 바로 연구 대기열로(참여 중일 때만, 배정대로 분석 — 빠짐 없이)
            Research.onRideFinished(this, row)
            return
        }
        SessionLog(this).append(s)
        // v0.8.0: 자세한 설문은 켠 사람에게만. 아니면 이모지 답(또는 24시간)을 기다리거나 바로 연구 대기열로.
        if (prefs.effectiveDetailSurvey) {
            prefs.addPendingSurvey(s.id)
            postSurveyNotification()
        } else if (quickAsked) {
            prefs.pendingQuickIds = prefs.pendingQuickIds + s.id
        } else {
            Research.onRideFinished(this, s.toRow())
        }
    }

    private fun postSurveyNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)
        val pi = PendingIntent.getActivity(
            this, 2, Intent(this, SurveyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val waiting = prefs.pendingSurveyIds.size
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(if (waiting > 1) T.r("탑승 설문 ${waiting}건", "$waiting ride surveys") else T.r("탑승 설문(10초)", "Ride survey (10 sec)"))
            .setContentText(T.r("멀미 정도를 0~10 중에 골라 주세요", "Rate your motion sickness from 0 to 10"))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(SURVEY_NOTIF_ID, n) }
    }

    private fun postProblemNotification(title: String, text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)
        val open = PendingIntent.getActivity(
            this, 3, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        ensureAlertChannel(nm)
        val n = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setOnlyAlertOnce(true)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(PROBLEM_NOTIF_ID, n) }
        lastProblem = text
    }

    /** '점이 멈췄어요 — 누르면 다시 시작': 누르면 서비스가 센서·점 창을 새로 붙인다(앱 화면을 열지 않음, v0.6.2). */
    private fun postRestartNotification(title: String, text: String) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureAlertChannel(nm)
        val restart = PendingIntent.getForegroundService(
            this, 8, Intent(this, CueService::class.java).setAction(ACTION_RESTART),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 9, Intent(this, CueService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setOnlyAlertOnce(true)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(restart)
            .setAutoCancel(true)
            .addAction(Notification.Action.Builder(null, T.r("다시 시작", "Restart"), restart).build())
            .addAction(Notification.Action.Builder(null, T.r("정지", "Stop"), stop).build())
            .build()
        runCatching { nm.notify(PROBLEM_NOTIF_ID, n) }
        lastProblem = text
    }

    /** 문제 알림은 '실행 중' 알림(조용함)과 따로, 보통 중요도로 보낸다(v0.2.2: 같은 조용한 채널이라 놓치기 쉬웠다). */
    // ---- v0.15.0 폰 높이 알림: 화면이 눈높이에 가까울수록 멀미가 덜했다(Kuiper, Bos, Diels 2018, 실차 N=18, 근거 보통) ----
    private var lowSinceMs = Long.MIN_VALUE
    private var postureNudged = false

    /**
     * 차를 타는 중에 폰을 거의 눕혀서(화면이 수평에서 [LOW_TILT_DEG]도 안쪽) [LOW_HOLD_MS] 넘게 보면 탑승마다 한 번 알린다.
     * 무릎 높이에서 내려다보는 자세라고 본다 [추정]. 손으로 움직이는 중에는 세지 않는다.
     */
    private fun checkPosture(g: Vec3, handHold: Boolean, now: Long) {
        if (postureNudged || !prefs.postureNudge || !currentContext.vehicle || handHold || !screenOn) { if (!handHold) lowSinceMs = Long.MIN_VALUE; return }
        val gn = sqrt(g.x * g.x + g.y * g.y + g.z * g.z)
        if (gn < 1f) return
        val tiltDeg = Math.toDegrees(kotlin.math.acos((kotlin.math.abs(g.z) / gn).toDouble().coerceIn(-1.0, 1.0)))
        if (tiltDeg >= LOW_TILT_DEG) { lowSinceMs = Long.MIN_VALUE; return }
        if (lowSinceMs == Long.MIN_VALUE) { lowSinceMs = now; return }
        if (now - lowSinceMs < LOW_HOLD_MS) return
        postureNudged = true
        diag("폰 높이 알림(화면이 ${tiltDeg.toInt()}도로 ${(now - lowSinceMs) / 1000}초)")
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureAlertChannel(nm)
        val text = T.r("화면이 눈높이에 가까울수록 멀미가 덜했어요. 폰을 조금 들어 앞 유리 쪽에 맞춰 보세요.",
            "Motion sickness was lower when the screen was closer to eye level. Raise your phone a little, toward the windshield.")
        val n = Notification.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(T.r("폰을 조금 들어 보세요", "Raise your phone a little"))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .setTimeoutAfter(2 * 60_000L)
            .build()
        runCatching { nm.notify(POSTURE_NOTIF_ID, n) }
    }

    private fun ensureAlertChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(ALERT_CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL_ID, T.r("점 문제 알림", "Dot problems"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = T.r("점이 멈추거나 꺼졌을 때 알려 줘요", "When the dots stop or turn off")
                    setShowBadge(false)
                }
            )
        }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, T.r("RideDots 실행 중", "RideDots running"), NotificationManager.IMPORTANCE_LOW).apply {
                    description = T.r("RideDots가 켜져 있는 동안 보여요", "Shown while RideDots is on")
                    setShowBadge(false)
                }
            )
        }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CueService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // v0.15.0 알림·타일·홈이 같은 상태를 말하게(검토 지적: 점이 숨어도 알림은 '점 표시 중'이었다).
        val base = statusLine(running, systemMode, CueDiagnostics.stalledNow, CueDiagnostics.active) +
            if (running && chosenByBandit) T.r("\n이번 방법: ${remedy.short}", "\nThis ride: ${remedy.short}") else ""
        val text = gaugeLine?.let { "$it\n$base" } ?: base
        val b = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(T.r("RideDots 켜짐", "RideDots on"))
            .setContentText(text.substringBefore('\n'))
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            // v0.5.0: '속 불편해요' = 나의 멀미 시작점 기록 + 바로 할 일(호흡·눈 감기) 화면.
            .addAction(Notification.Action.Builder(null, if (onsetDose == null) T.r("불편할 때 누르기", "I feel sick") else T.r("호흡하기", "Breathe"), breathIntent(4, onset = onsetDose == null)).build())
            .addAction(Notification.Action.Builder(null, T.r("정지", "Stop"), stop).build())

        return b.build()
    }

    private fun notifyStateChanged() {
        currentShowCues = if (running) showCues else true
        currentSystemMode = running && systemMode
        listeners.toList().forEach { it() }
        runCatching {
            TileService.requestListeningState(this, android.content.ComponentName(this, CueTileService::class.java))
        }
    }

    private fun publishSeeThrough(level: Float, active: Boolean) {
        if (level == seeThroughLevel && active == seeThroughActive) return
        seeThroughLevel = level; seeThroughActive = active
        seeThroughListener?.invoke(level, active)
    }

    override fun onDestroy() {
        if (debugInstance === this) debugInstance = null
        if (live === this) live = null
        publishSeeThrough(0f, false)
        if (running) {
            running = false
            handler.removeCallbacks(tick)
            motionTestUntilMs = Long.MIN_VALUE
            sensors.unregisterListener(this)
            unregisterScreenSignals()
            stopRecording()
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            saveDose()
            saveAi()
            if (research) saveSession("system", false)
            forecastNow = null; remedyNow = null
            gaugeLine = null
            notifyStateChanged()
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "io.github.manaofacsha.ridedots.STOP"
        const val ACTION_ONSET = "io.github.manaofacsha.ridedots.ONSET"
        const val ACTION_RESTART = "io.github.manaofacsha.ridedots.RESTART"
        const val ACTION_BREATH = "io.github.manaofacsha.ridedots.BREATH"
        const val ACTION_CORRECT = "io.github.manaofacsha.ridedots.CORRECT"
        const val EXTRA_CTX = "ctx"
        /** '이른 알림' 완화법의 예보 경계(보통은 '곧 불편' 50%) [설계 선택] */
        const val EARLY_WARN_P = 0.35
        /** 밤·터널에 점 창 불투명도를 최대 몇 %p 올릴지 [추정] — 눈에 띄는 변화가 아니라 '조금 또렷하게' */
        const val VIS_OPACITY_BOOST_PCT = 10
        /** 바깥이 안 보일 때 자동 투명화를 얼마나 줄일지(1 = 완전히 끔) [추정] */
        const val SEE_THROUGH_NIGHT_DAMP = 0.8f
        private const val QUICK_MIN_SEC = 300.0

        /** v0.8.0 지금 멀미 예보(홈 화면용). 꺼져 있거나 1분 전이면 null */
        @Volatile var forecastNow: Forecast.Now? = null
            private set
        /** 이번 탑승에서 '속 불편해요'를 이미 눌렀는지(홈 버튼 글자용) */
        @Volatile var onsetMarked = false
            private set
        /** 맞춤 찾기가 이번 탑승에 고른 완화법(맞춤 찾기를 안 쓰면 null) */
        @Volatile var remedyNow: Remedy? = null
            private set

        /** 호흡 도우미를 스스로 열었음(약한 신호) */
        fun noteBreath(ctx: Context) {
            if (!running) return
            runCatching { ctx.startService(Intent(ctx, CueService::class.java).setAction(ACTION_BREATH)) }
        }

        /** 사용자 정정 '지금 ○○예요' */
        fun correctContext(ctx: Context, c: Ctx) {
            if (!running) return
            runCatching { ctx.startService(Intent(ctx, CueService::class.java).setAction(ACTION_CORRECT).putExtra(EXTRA_CTX, c.name)) }
        }
        private const val WARN_CHANNEL_ID = "sickness_warn"
        private const val WARN_NOTIF_ID = 5
        private const val GOTOFF_NOTIF_ID = 6
        private const val POSTURE_NOTIF_ID = 9
        const val LOW_TILT_DEG = 35.0
        const val LOW_HOLD_MS = 3 * 60_000L
        private const val CHANNEL_ID = "running"
        private const val ALERT_CHANNEL_ID = "alerts"
        private const val NOTIF_ID = 1
        private const val SURVEY_NOTIF_ID = 2
        private const val PROBLEM_NOTIF_ID = 3

        /** 2026-12-17 자동 투명화(실험): 0 = 평소, 1 = 최대 투명. 화면(MainActivity)이 매 프레임 읽어 창을 옅게 한다. */
        @Volatile var seeThroughLevel = 0f
            private set
        @Volatile var seeThroughActive = false
            private set
        /** 투명화 값이 바뀔 때 불린다(메인 스레드). 화면이 등록·해제. */
        @Volatile var seeThroughListener: ((Float, Boolean) -> Unit)? = null
        /** 2026-12-17 XR: 앱 창 크기·위치(앱 화면이 scenecore 로 읽어 넣는다). 점 띠가 앱 창을 피하게 한다. 폰은 늘 null. */
        @Volatile var xrPanel: io.github.manaofacsha.ridedots.ui.XrBand.Panel? = null
            private set
        @Volatile private var live: CueService? = null
        fun setXrPanel(p: io.github.manaofacsha.ridedots.ui.XrBand.Panel?) {
            xrPanel = p
            live?.let { s -> s.handler.post { s.pushXrPanel() } }
        }
        /** 디버그 빌드 전용: 실행 중인 서비스(센서 재생이 값을 넣을 곳). 릴리스에서는 늘 null. */
        @Volatile var debugInstance: CueService? = null
            private set

        @Volatile var running = false
        /** v0.17.0 지금 쓰는 주행 기록 파일 이름(설정 화면 표시·지우기에서 제외). 없으면 null. */
        @Volatile var recordingFile: String? = null
        @Volatile var recordingSinceMs = 0L
            private set

        /** 이번 탑승에서 점을 보이는지(연구 비교 조건 반영). 화면 상태 문구용. */
        @Volatile var currentShowCues = true
            private set

        /** 이번 탑승이 '예보만'(점은 시스템 것) 모드인지 */
        @Volatile var currentSystemMode = false
            private set

        /** 가속도계만 있는 기기에서 '간이 센서' 모드로 동작 중인지. */
        @Volatile var fallbackMode = false
            private set

        /** 진단 화면의 '움직임 확인': 이 시각(elapsedRealtime ms)까지 손 억제·자동 숨김을 끈다. */
        @Volatile var motionTestUntilMs = Long.MIN_VALUE

        /** v0.6.0 지금 인식된 상황(홈·타일용) */
        @Volatile var currentContext: Ctx = Ctx.UNKNOWN
            private set

        /** 알림·타일·홈이 함께 쓰는 지금 상태 한 줄 */
        fun statusLine(running: Boolean, systemMode: Boolean, stalled: Boolean, active: Boolean): String = when {
            !running -> T.r("시작하는 중", "Starting")
            systemMode -> T.r("예보만 켜짐", "Forecast only")
            stalled -> T.r("센서 다시 켜는 중, 점은 그대로 있어요", "Restarting sensors, dots stay on screen")
            !active -> T.r("점을 잠깐 숨겼어요, 흔들리면 다시 떠요", "Dots hidden for now, back when it shakes")
            else -> T.r("점 표시 중", "Showing dots")
        }

        /** v0.13.0 지금 점 배치(진단용) */
        @Volatile var cueLayoutNow: io.github.manaofacsha.ridedots.ui.CueLayout.Plan? = null
            private set

        /** 탑승 중 멀미 게이지 한 줄(홈 화면용). 꺼져 있으면 null. */
        @Volatile var gaugeLine: String? = null
            private set

        /** '속 불편해요'(호흡 화면에서 부른다): 실행 중일 때만 시작점을 기록한다. */
        fun markOnset(ctx: Context) {
            if (!running) return
            runCatching { ctx.startService(Intent(ctx, CueService::class.java).setAction(ACTION_ONSET)) }
        }

        /** 최근에 서비스가 스스로 멈춘 이유(화면 표시용). */
        @Volatile var lastProblem: String? = null

        /** 화면(메인 화면·타일)이 상태 변경을 알 수 있도록 하는 간단한 콜백 목록(메인 스레드 전용). */
        val listeners = mutableSetOf<() -> Unit>()

        fun start(ctx: Context) {
            lastProblem = null
            ctx.startForegroundService(Intent(ctx, CueService::class.java))
        }

        fun stop(ctx: Context) {
            if (!running) return
            ctx.startService(Intent(ctx, CueService::class.java).setAction(ACTION_STOP))
        }

        /**
         * 앱이 강제 종료되어 마무리되지 못한 탑승 기록을 CSV 에 옮긴다(end_reason=interrupted).
         * 서비스가 돌고 있지 않을 때만 호출해야 한다.
         */
        fun recoverOpenSession(ctx: Context) {
            val prefs = Prefs(ctx)
            val line = prefs.openSessionRow ?: return
            prefs.openSessionRow = null
            val row = SessionLog.fromLine(line)
            val id = row["session_id"].orEmpty()
            val dur = row["duration_s"]?.toLongOrNull() ?: 0L
            if (id.isEmpty()) return
            if (dur < 30) {
                SessionLog(ctx).appendRow(row + ("end_reason" to "short"))
                Research.onRideFinished(ctx, row + ("end_reason" to "short"))
                return
            }
            SessionLog(ctx).appendRow(row)
            // v0.9.0: 질문 받기를 켠 사람만 설문 대기. 아니면 설문 없이 바로 연구 대기열로(참여 중일 때만).
            if (prefs.effectiveDetailSurvey) prefs.addPendingSurvey(id) else Research.onRideFinished(ctx, row)
        }
    }
}
