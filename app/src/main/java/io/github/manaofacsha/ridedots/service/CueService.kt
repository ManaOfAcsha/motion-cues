package io.github.manaofacsha.ridedots.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.Settings
import android.service.quicksettings.TileService
import android.view.WindowManager
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.motion.AutoHide
import io.github.manaofacsha.ridedots.motion.LowPass
import io.github.manaofacsha.ridedots.motion.MotionProcessor
import io.github.manaofacsha.ridedots.motion.SessionStats
import io.github.manaofacsha.ridedots.motion.Vec3
import io.github.manaofacsha.ridedots.research.SessionLog
import io.github.manaofacsha.ridedots.ui.DotsOverlayView
import io.github.manaofacsha.ridedots.ui.MainActivity
import io.github.manaofacsha.ridedots.ui.SurveyActivity
import java.util.UUID

/**
 * 포그라운드 서비스: 센서 → 계산 → 다른 앱 위 오버레이(터치 통과).
 * 네트워크를 쓰지 않으며, 연구 기록이 켜진 경우에만 세션 요약을 기기 안에 남긴다.
 */
class CueService : Service(), SensorEventListener, SharedPreferences.OnSharedPreferenceChangeListener {

    private lateinit var prefs: Prefs
    private lateinit var sensors: SensorManager
    private lateinit var wm: WindowManager
    private var overlay: DotsOverlayView? = null

    private val processor = MotionProcessor()
    private val autoHide = AutoHide()
    private var stats = SessionStats()

    // 센서 상태
    private var gravity: Vec3? = null
    private var useFallback = false
    private val fallbackGravity = LowPass(0.3f)
    private var lastFallbackNs = 0L

    private var sessionStartMs = 0L
    private var showCues = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        sensors = getSystemService(SENSOR_SERVICE) as SensorManager
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopEverything(fromUser = true)
            return START_NOT_STICKY
        }
        if (running) return START_NOT_STICKY
        startInForeground()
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
        running = true
        sessionStartMs = System.currentTimeMillis()
        stats = SessionStats()
        processor.reset()
        gravity = null
        showCues = !prefs.researchEnabled || prefs.researchCuesOn
        applySettings()
        if (showCues && Settings.canDrawOverlays(this)) addOverlay()
        registerSensors()
        prefs.sp.registerOnSharedPreferenceChangeListener(this)
        notifyStateChanged()
    }

    private fun registerSensors() {
        val linear = sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        val grav = sensors.getDefaultSensor(Sensor.TYPE_GRAVITY)
        useFallback = linear == null || grav == null
        if (!useFallback) {
            sensors.registerListener(this, linear, SensorManager.SENSOR_DELAY_GAME)
            sensors.registerListener(this, grav, SensorManager.SENSOR_DELAY_GAME)
        } else {
            // 가속도계만 있는 기기: 느린 저역 필터로 중력을 추정해 뺀다(정확도 낮음).
            fallbackGravity.reset(); lastFallbackNs = 0L
            sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)?.let {
                sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME)
            }
        }
    }

    private fun addOverlay() {
        val v = DotsOverlayView(this)
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        )
        // 안드로이드 12+ 는 불투명도 0.8 을 넘는 오버레이 아래로는 터치를 넘기지 않는다.
        lp.alpha = (prefs.opacityPct / 100f).coerceIn(0.2f, 0.8f)
        if (Build.VERSION.SDK_INT >= 28) {
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        lp.title = "RideDots"
        try {
            wm.addView(v, lp)
            overlay = v
            applySettings()
        } catch (e: Exception) {
            overlay = null
        }
    }

    private fun removeOverlay() {
        overlay?.let { runCatching { wm.removeView(it) } }
        overlay = null
    }

    private fun applySettings() {
        processor.sensitivity = prefs.sensitivityPct / 100f
        overlay?.let { v ->
            v.dotSizeDp = prefs.dotSizeDp
            v.dotCount = prefs.dotCount
            val lp = v.layoutParams as? WindowManager.LayoutParams
            if (lp != null) {
                lp.alpha = (prefs.opacityPct / 100f).coerceIn(0.2f, 0.8f)
                runCatching { wm.updateViewLayout(v, lp) }
            }
        }
    }

    override fun onSharedPreferenceChanged(sp: SharedPreferences?, key: String?) {
        applySettings()
    }

    @Suppress("DEPRECATION")
    private fun displayRotation(): Int = wm.defaultDisplay?.rotation ?: 0

    override fun onSensorChanged(e: SensorEvent) {
        val linear: Vec3
        val grav: Vec3
        when (e.sensor.type) {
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
        val off = processor.process(linear, grav, displayRotation(), e.timestamp)
        val mag = processor.lastRide.magnitude
        stats.add(mag)
        overlay?.let { v ->
            v.setOffset(off.x, off.y)
            val visible = !prefs.autoHide || autoHide.update(mag, SystemClock.elapsedRealtime())
            v.setFade(if (visible) 1f else 0f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}

    private fun stopEverything(fromUser: Boolean) {
        if (running) {
            sensors.unregisterListener(this)
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            running = false
            if (prefs.researchEnabled) saveSession()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        notifyStateChanged()
    }

    private fun saveSession() {
        val end = System.currentTimeMillis()
        if (end - sessionStartMs < 30_000) return // 30초 미만은 실수로 켠 것으로 보고 저장하지 않음
        val id = UUID.randomUUID().toString().substring(0, 8)
        SessionLog(this).append(
            SessionLog.Session(
                id = id, startMs = sessionStartMs, endMs = end,
                condition = if (showCues) "cues_on" else "cues_off",
                dotSizeDp = prefs.dotSizeDp, dotCount = prefs.dotCount,
                opacityPct = prefs.opacityPct, sensitivityPct = prefs.sensitivityPct,
                autoHide = prefs.autoHide,
                sensorSource = if (useFallback) "accel_fallback" else "linear+gravity",
                samples = stats.samples, meanAcc = stats.mean, p95Acc = stats.percentile(0.95f),
                maxAcc = stats.max, movingFraction = stats.movingFraction,
                appVersion = BuildConfig.VERSION_NAME,
            )
        )
        prefs.pendingSurveyId = id
        postSurveyNotification()
    }

    private fun postSurveyNotification() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val pi = PendingIntent.getActivity(
            this, 2, Intent(this, SurveyActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle("탑승 후 설문 (10초)")
            .setContentText("멀미가 얼마나 심했는지 0~10 으로 남겨 주세요.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(SURVEY_NOTIF_ID, n) }
    }

    private fun buildNotification(): Notification {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "멀미 점 실행 중", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "점이 켜져 있는 동안 표시되는 알림"
                    setShowBadge(false)
                }
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, CueService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val research = prefs.researchEnabled
        val text = when {
            research && !prefs.researchCuesOn -> "연구 기록 중 · 이번 탑승은 점 숨김(비교용)"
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
        listeners.toList().forEach { it() }
        runCatching {
            TileService.requestListeningState(this, android.content.ComponentName(this, CueTileService::class.java))
        }
    }

    override fun onDestroy() {
        if (running) {
            sensors.unregisterListener(this)
            prefs.sp.unregisterOnSharedPreferenceChangeListener(this)
            removeOverlay()
            running = false
            if (prefs.researchEnabled) saveSession()
            notifyStateChanged()
        }
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "io.github.manaofacsha.ridedots.STOP"
        private const val CHANNEL_ID = "running"
        private const val NOTIF_ID = 1
        private const val SURVEY_NOTIF_ID = 2

        @Volatile var running = false
            private set

        /** 화면(메인 화면·타일)이 상태 변경을 알 수 있도록 하는 간단한 콜백 목록(메인 스레드 전용). */
        val listeners = mutableSetOf<() -> Unit>()

        fun start(ctx: Context) {
            ctx.startForegroundService(Intent(ctx, CueService::class.java))
        }

        fun stop(ctx: Context) {
            if (!running) return
            ctx.startService(Intent(ctx, CueService::class.java).setAction(ACTION_STOP))
        }
    }
}
