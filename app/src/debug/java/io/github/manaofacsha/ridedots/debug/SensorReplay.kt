package io.github.manaofacsha.ridedots.debug

import android.content.Context
import android.hardware.Sensor
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.manaofacsha.ridedots.service.CueService

/**
 * 디버그 빌드 전용 센서 재생(2026-12-17). assets/replay 의 CSV 를 실제 시간 속도로 CueService 계산 경로에 넣는다.
 * CSV 열: t_ms, lin_x, lin_y, lin_z (선형 가속, m/s²), grav_x, grav_y, grav_z (중력, m/s²), gyro_x, gyro_y, gyro_z (rad/s), [lux, hour].
 * 기기 좌표계. lux = 주변 밝기(빛 센서로 넣음, 0.2초마다), hour = 그 순간의 현지 시각(시, 소수 가능; 음수면 실제 시계).
 * 만드는 법: scripts/gen_replay_csv.py
 */
object SensorReplay {
    private class Row(val tMs: Long, val lin: FloatArray, val grav: FloatArray, val gyro: FloatArray, val lux: Float, val hour: Float)

    private val handler = Handler(Looper.getMainLooper())
    private var rows: List<Row> = emptyList()
    private var idx = 0
    private var startMs = 0L
    private var loop = false
    private var svc: CueService? = null
    private var segLabel = ""

    fun start(ctx: Context, service: CueService, asset: String, loop: Boolean) {
        stop()
        rows = ctx.assets.open(asset).bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() && !it.startsWith("t_ms") && !it.startsWith("#") }.map { l ->
                val c = l.split(',').map { it.trim().toFloat() }
                Row(c[0].toLong(), floatArrayOf(c[1], c[2], c[3]), floatArrayOf(c[4], c[5], c[6]), floatArrayOf(c[7], c[8], c[9]),
                    c.getOrElse(10) { Float.NaN }, c.getOrElse(11) { -1f })
            }.toList()
        }
        this.loop = loop; svc = service; idx = 0; startMs = SystemClock.elapsedRealtime()
        // 시각을 먼저 맞춘 뒤 재생 상태로(첫 '바깥 보임' 계산이 실제 시계로 시작하지 않게).
        rows.firstOrNull()?.hour?.takeIf { it >= 0f }?.let { service.debugSetClock(epochAtHour(it)); lastHour = it }
        service.debugSetReplay(true)
        Log.i(DebugReceiver.TAG, "REPLAY start $asset rows=${rows.size} loop=$loop t=$startMs")
        handler.post(step)
    }

    private var lastHour = Float.NaN

    /** 오늘 날짜의 현지 [hour] 시 → epoch ms */
    private fun epochAtHour(hour: Float): Long {
        val c = java.util.Calendar.getInstance()
        c.set(java.util.Calendar.HOUR_OF_DAY, 0); c.set(java.util.Calendar.MINUTE, 0); c.set(java.util.Calendar.SECOND, 0); c.set(java.util.Calendar.MILLISECOND, 0)
        return c.timeInMillis + (hour * 3_600_000L).toLong()
    }

    fun stop() {
        handler.removeCallbacks(step)
        svc?.debugSetClock(Long.MIN_VALUE); lastHour = Float.NaN
        svc?.debugSetReplay(false)
        svc = null
    }

    private val step = object : Runnable {
        override fun run() {
            val s = svc ?: return
            if (!CueService.running) { stop(); return }
            val elapsed = SystemClock.elapsedRealtime() - startMs
            while (idx < rows.size && rows[idx].tMs <= elapsed) {
                val r = rows[idx]
                val ns = SystemClock.elapsedRealtimeNanos()
                s.debugInject(Sensor.TYPE_GYROSCOPE, r.gyro[0], r.gyro[1], r.gyro[2], ns)
                s.debugInject(Sensor.TYPE_GRAVITY, r.grav[0], r.grav[1], r.grav[2], ns)
                s.debugInject(Sensor.TYPE_LINEAR_ACCELERATION, r.lin[0], r.lin[1], r.lin[2], ns)
                if (!r.lux.isNaN() && idx % 10 == 0) s.debugInject(Sensor.TYPE_LIGHT, r.lux, 0f, 0f, ns)
                if (r.hour >= 0f && (lastHour.isNaN() || kotlin.math.abs(r.hour - lastHour) >= 0.01f)) { s.debugSetClock(epochAtHour(r.hour)); lastHour = r.hour }
                if (idx % 50 == 0) Log.i(DebugReceiver.TAG, "REPLAY t=${r.tMs}ms lin=(%.2f,%.2f,%.2f) grav=(%.2f,%.2f,%.2f) lux=%.0f hour=%.2f seeThrough=%.2f".format(
                    r.lin[0], r.lin[1], r.lin[2], r.grav[0], r.grav[1], r.grav[2], r.lux, r.hour, CueService.seeThroughLevel))
                idx++
            }
            if (idx >= rows.size) {
                if (loop) { idx = 0; startMs = SystemClock.elapsedRealtime(); Log.i(DebugReceiver.TAG, "REPLAY loop") }
                else { Log.i(DebugReceiver.TAG, "REPLAY done"); stop(); return }
            }
            handler.postDelayed(this, 10)
        }
    }
}
