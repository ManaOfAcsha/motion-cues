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
import android.os.IBinder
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
import io.github.manaofacsha.ridedots.motion.AutoHide
import io.github.manaofacsha.ridedots.motion.Fader
import io.github.manaofacsha.ridedots.motion.HandMotionGuard
import io.github.manaofacsha.ridedots.motion.LowPass
import io.github.manaofacsha.ridedots.motion.MotionProcessor
import io.github.manaofacsha.ridedots.motion.SessionStats
import io.github.manaofacsha.ridedots.motion.Vec3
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

    private val processor = MotionProcessor()
    private val autoHide = AutoHide()
    private val guard = HandMotionGuard()
    private val fader = Fader()
    private var stats = SessionStats()

    // 센서 상태
    private var gravity: Vec3? = null
    private var useFallback = false
    private var hasGyro = false
    private val fallbackGravity = LowPass(0.3f)
    private var lastFallbackNs = 0L
    private var lastFrameMs = 0L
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

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything("user")
            return START_NOT_STICKY
        }
        // startForegroundService 로 시작된 경우 항상 startForeground 를 먼저 불러야 한다(빠른 두 번 누름 대비).
        startInForeground()
        if (running) return START_NOT_STICKY
        begin()
        return START_NOT_STICKY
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
        sessionId = UUID.randomUUID().toString().substring(0, 8)
        sessionStartMs = System.currentTimeMillis()
        stats = SessionStats()
        processor.reset()
        gravity = null
        settingsChanged = false
        screenOn = true; screenOffTotalMs = 0L
        presetAtStart = prefs.currentPresetId()

        research = prefs.researchEnabled
        if (research && prefs.researchRandomize) {
            val (cond, idx) = prefs.takeNextCondition()
            showCues = cond; assignment = "random_block"; scheduleIndex = idx
        } else {
            showCues = !research || prefs.researchCuesOn
            assignment = "manual"; scheduleIndex = 0
        }

        applySettings()
        overlayOk = false
        if (showCues) {
            if (!Settings.canDrawOverlays(this) || !addOverlay()) {
                // 점을 띄울 수 없으면 '켜짐'인 척하지 않고 멈춘 뒤 이유를 알린다.
                running = false
                postProblemNotification("점을 띄우지 못했어요", "'다른 앱 위에 표시' 권한이 꺼져 있습니다. 앱을 열어 권한을 켜 주세요.")
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                notifyStateChanged()
                return
            }
            overlayOk = true
        }
        val now = SystemClock.elapsedRealtime()
        autoHide.poke(now) // 켠 직후 30초는 보여서 동작을 확인할 수 있게
        lastFrameMs = now; lastPermCheckMs = now; lastCheckpointMs = now
        registerSensors()
        registerReceiver(screenReceiver, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON)
        })
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        // 알림 문구가 이번 탑승 조건을 반영하도록 다시 붙인다
        startInForeground()
        if (research) checkpoint()
        notifyStateChanged()
    }

    private fun registerSensors() {
        val linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val grav = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        val gyro = sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
        useFallback = linear == null || grav == null
        hasGyro = gyro != null
        if (!useFallback) {
            sensors.registerListener(this, linear, SensorManager.SENSOR_DELAY_GAME)
            sensors.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME)
        } else {
            // 가속도계만 있는 기기: 느린 저역 필터로 중력을 추정해 뺀다(정확도 낮음 — 화면에 '간이 센서'로 표시).
            fallbackGravity.reset(); lastFallbackNs = 0L
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
        if (gyro != null) sensors.registerListener(this, gyro, SensorManager.SENSOR_DELAY_GAME)
        fallbackMode = useFallback
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            if (!running) return
            when (i?.action) {
                Intent.ACTION_SCREEN_OFF -> if (screenOn) {
                    // 화면이 꺼져 있는 동안은 센서를 멈춘다(배터리 절약, 통계에서 제외).
                    screenOn = false
                    screenOffSinceMs = SystemClock.elapsedRealtime()
                    sensors.unregisterListener(this@CueService)
                }
                Intent.ACTION_SCREEN_ON -> if (!screenOn) {
                    screenOn = true
                    screenOffTotalMs += SystemClock.elapsedRealtime() - screenOffSinceMs
                    processor.reset(); gravity = null
                    registerSensors()
                }
            }
        }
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
        val widthPx = (DotsOverlayView.STRIP_WIDTH_DP * density).toInt()
        for (right in listOf(false, true)) {
            val v = DotsOverlayView(ctx, right)
            var flags = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
            if (Build.VERSION.SDK_INT < 30) flags = flags or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            val lp = WindowManager.LayoutParams(
                widthPx,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                flags,
                PixelFormat.TRANSLUCENT,
            )
            lp.gravity = Gravity.TOP or (if (right) Gravity.RIGHT else Gravity.LEFT)
            // 안드로이드 12+ 는 불투명도 0.8 을 넘는 오버레이 아래로는 터치를 넘기지 않는다.
            lp.alpha = alphaFor(prefs.opacityPct)
            if (Build.VERSION.SDK_INT >= 30) {
                // 상태바·내비게이션바·카메라 구멍을 피해서 배치(가로 화면에서 점이 내비바 밑에 숨지 않게).
                lp.fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
            }
            lp.title = if (right) "RideDots-R" else "RideDots-L"
            try {
                manager.addView(v, lp)
                overlays += v
            } catch (e: Exception) {
                removeOverlay()
                return false
            }
        }
        applySettings()
        return true
    }

    private fun removeOverlay() {
        overlays.forEach { v -> runCatching { wm?.removeView(v) } }
        overlays.clear()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // 접이식 기기 안/바깥 화면 전환 등으로 밀도가 바뀌면 띠 창을 다시 만든다.
        if (running && overlays.isNotEmpty() && newConfig.densityDpi != overlayDensityDpi) {
            if (!addOverlay()) stopEverything("overlay_lost")
        }
    }

    private fun alphaFor(pct: Int) = (pct / 100f).coerceIn(0.2f, 0.8f)

    private fun applySettings() {
        processor.sensitivity = prefs.sensitivityPct / 100f
        processor.cutoffHz = prefs.cutoffDeciHz / 10f
        for (v in overlays) {
            v.dotSizeDp = prefs.dotSizeDp
            v.dotCount = prefs.dotCount
            val lp = v.layoutParams as? WindowManager.LayoutParams ?: continue
            val a = alphaFor(prefs.opacityPct)
            if (lp.alpha != a) {
                lp.alpha = a
                runCatching { wm?.updateViewLayout(v, lp) }
            }
        }
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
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
        val linear: Vec3
        val grav: Vec3
        when (e.sensor.type) {
            Sensor.TYPE_GYROSCOPE -> {
                val (x, y, z) = Triple(e.values[0], e.values[1], e.values[2])
                guard.onGyro(sqrt(x * x + y * y + z * z), SystemClock.elapsedRealtime())
                return
            }
            Sensor.TYPE_GRAVITY -> { gravity = Vec3(e.values[0], e.values[1], e.values[2]); return }
            Sensor.TYPE_LINEAR_ACCELERATION -> {
                grav = gravity ?: return
                linear = Vec3(e.values[0], e.values[1], e.values[2])
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val raw = Vec3(e.values[0], e.values[1], e.values[2])
                val dt = if (lastFallbackNs == 0L) 0f else (e.timestamp - lastFallbackNs) / 1e9f
                lastFallbackNs = e.timestamp
                grav = fallbackGravity.update(raw, dt)
                linear = raw - grav
            }
            else -> return
        }
        val now = SystemClock.elapsedRealtime()
        val off = processor.process(linear, grav, displayRotation(), e.timestamp)
        val mag = processor.lastRide.magnitude
        val g = if (hasGyro) guard.update(now) else 1f
        val handMoving = g < 0.5f
        val active = !prefs.autoHide || autoHide.update(if (handMoving) 0f else mag, now)
        val dt = ((now - lastFrameMs).coerceIn(0L, 500L)) / 1000f
        lastFrameMs = now
        val fade = fader.update(if (active) 1f else 0f, dt) * g
        for (v in overlays) {
            v.setOffset(off.x * g, off.y * g)
            v.setFade(fade)
        }
        if (!handMoving) stats.add(mag, overlayOk && fade > 0.5f)

        if (now - lastPermCheckMs > 3000) {
            lastPermCheckMs = now
            if (overlayOk && !Settings.canDrawOverlays(this)) {
                postProblemNotification("점이 꺼졌어요", "'다른 앱 위에 표시' 권한이 꺼져서 멈췄습니다.")
                stopEverything("overlay_lost")
                return
            }
        }
        if (research && now - lastCheckpointMs > 60_000) {
            lastCheckpointMs = now
            checkpoint()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun snapshot(endReason: String): SessionLog.Session {
        val end = System.currentTimeMillis()
        val offMs = screenOffTotalMs + if (!screenOn) SystemClock.elapsedRealtime() - screenOffSinceMs else 0L
        return SessionLog.Session(
            id = sessionId, startMs = sessionStartMs, endMs = end,
            condition = when {
                !showCues -> "cues_off"
                overlayOk -> "cues_on"
                else -> "cues_failed"
            },
            assignment = assignment, scheduleIndex = scheduleIndex, overlayOk = overlayOk,
            preset = if (settingsChanged) prefs.currentPresetId() else presetAtStart,
            dotSizeDp = prefs.dotSizeDp, dotCount = prefs.dotCount,
            opacityPct = prefs.opacityPct, sensitivityPct = prefs.sensitivityPct,
            autoHide = prefs.autoHide, cutoffHz = prefs.cutoffDeciHz / 10f,
            settingsChanged = settingsChanged,
            sensorSource = if (useFallback) "accel_fallback" else "linear+gravity",
            gyroGuard = hasGyro,
            samples = stats.samples, meanAcc = stats.mean, p95Acc = stats.percentile(0.95f),
            maxAcc = stats.max, movingFraction = stats.movingFraction, visibleFraction = stats.visibleFraction,
            screenOffSec = offMs / 1000,
            endReason = endReason,
            appVersion = BuildConfig.VERSION_NAME,
        )
    }

    /** 1분마다 진행 중 탑승을 중간 저장(제조사 배터리 관리 등으로 앱이 강제 종료돼도 기록이 남게). */
    private fun checkpoint() {
        prefs.openSessionRow = SessionLog.toLine(snapshot("interrupted").toRow())
    }

    private fun stopEverything(endReason: String) {
        if (running) {
            running = false
            sensors.unregisterListener(this)
            runCatching { unregisterReceiver(screenReceiver) }
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            if (research) saveSession(endReason)
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        notifyStateChanged()
        // 점 표시 중에 미뤄 둔 업데이트가 있으면 알림으로 알려 준다.
        io.github.manaofacsha.ridedots.update.Updater.onCueStopped(this)
    }

    private fun saveSession(endReason: String) {
        val s = snapshot(endReason)
        prefs.openSessionRow = null
        if (s.endMs - s.startMs < 30_000) return // 30초 미만은 실수로 켠 것으로 보고 저장하지 않음
        SessionLog(this).append(s)
        prefs.addPendingSurvey(s.id)
        postSurveyNotification()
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
            .setContentTitle(if (waiting > 1) "탑승 후 설문 (${waiting}건 대기)" else "탑승 후 설문 (10초)")
            .setContentText("멀미가 얼마나 심했는지 0~10 으로 남겨 주세요.")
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
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(PROBLEM_NOTIF_ID, n) }
        lastProblem = text
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "멀미 점 실행 중", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "점이 켜져 있는 동안 표시되는 알림"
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
        val text = when {
            !running -> "시작하는 중…"
            research && !showCues -> "연구 기록 중 · 이번 탑승은 점 숨김(비교용)"
            research -> "점 표시 중 · 연구 기록 중"
            else -> "화면 가장자리 점이 차의 움직임을 보여줍니다"
        }
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle("RideDots 켜짐")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .addAction(Notification.Action.Builder(null, "정지", stop).build())
            .build()
    }

    private fun notifyStateChanged() {
        currentShowCues = if (running) showCues else true
        listeners.toList().forEach { it() }
        runCatching {
            TileService.requestListeningState(this, android.content.ComponentName(this, CueTileService::class.java))
        }
    }

    override fun onDestroy() {
        if (running) {
            running = false
            sensors.unregisterListener(this)
            runCatching { unregisterReceiver(screenReceiver) }
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            if (research) saveSession("system")
            notifyStateChanged()
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "io.github.manaofacsha.ridedots.STOP"
        private const val CHANNEL_ID = "running"
        private const val NOTIF_ID = 1
        private const val SURVEY_NOTIF_ID = 2
        private const val PROBLEM_NOTIF_ID = 3

        @Volatile var running = false
            private set

        /** 이번 탑승에서 점을 보이는지(연구 비교 조건 반영). 화면 상태 문구용. */
        @Volatile var currentShowCues = true
            private set

        /** 가속도계만 있는 기기에서 '간이 센서' 모드로 동작 중인지. */
        @Volatile var fallbackMode = false
            private set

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
            if (id.isEmpty() || dur < 30) return
            SessionLog(ctx).appendRow(row)
            prefs.addPendingSurvey(id)
        }
    }
}
