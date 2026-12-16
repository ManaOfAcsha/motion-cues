package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.motion.Vec3
import java.io.BufferedWriter
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * v0.17.0 '이번 주행 기록하기'(설정, 기본 꺼짐). 점이 켜져 있는 동안 센서 값을 **이 폰 안의 파일에만** 적는다.
 * 네트워크로 보내지 않는다. 사용자가 공유 시트로 직접 내보낼 때만 밖으로 나간다(CsvProvider, 읽기 전용·일시 권한).
 *
 * 왜: 자동 투명화·밤/터널 감지의 숫자(문턱·유지 시간)는 모두 [추정]이라, 실제 주행 기록으로 다시 맞춰야 한다.
 * 데스크톱에서 `scripts/analyze_ride.py` 가 같은 계산으로 다시 돌려 본다(사용법: docs/research/drive_recording_howto.md).
 *
 * 파일: filesDir/rides/ride_yyyyMMdd_HHmmss.csv. 첫 줄은 '#' 설명(시간대 등), 다음 줄 머리글, 그다음 한 줄 = 한 가속 샘플(최대 50 Hz).
 * 열 0~11 은 디버그 센서 재생(SensorReplay)과 같은 순서라 기록을 그대로 재생에도 쓸 수 있다.
 *  t_ms(시작부터 ms), lin_x..z(점 계산에 쓴 중력 뺀 가속, m/s²), grav_x..z(중력, m/s²), gyro_x..z(rad/s, 마지막 값),
 *  lux(밝기, 마지막 값, 없으면 NaN), hour(현지 시각, 시), prox_near(1=가려짐, 0=아님, -1=모름), rotation(화면 회전 0..3), epoch_ms
 * 크기: 약 15 MB/시간. 한 번에 최대 [MAX_MS](3시간)까지, 최근 [KEEP]개 파일만 남긴다.
 */
class RideRecorder(private val dir: File) {
    var file: File? = null; private set
    var rows = 0; private set
    val active: Boolean get() = writer != null

    private var writer: BufferedWriter? = null
    private var t0 = 0L
    private var lastRowMs = Long.MIN_VALUE
    private var lastFlushMs = 0L
    private var tz: TimeZone = TimeZone.getDefault()

    // 마지막으로 받은 값(가속 샘플마다 함께 적는다)
    private val gyro = FloatArray(3)
    private var lux = Float.NaN
    private var near = -1

    fun onGyro(x: Float, y: Float, z: Float) { gyro[0] = x; gyro[1] = y; gyro[2] = z }
    fun onLight(v: Float) { lux = v }
    fun onProximity(isNear: Boolean) { near = if (isNear) 1 else 0 }

    /** 새 파일을 열고 기록을 시작한다. 실패하면 null. */
    fun start(nowElapsedMs: Long, epochMs: Long, zone: TimeZone = TimeZone.getDefault()): File? {
        stop()
        return runCatching {
            dir.mkdirs()
            prune(dir, KEEP - 1)
            val f = File(dir, fileName(epochMs, zone))
            val w = f.bufferedWriter(Charsets.UTF_8, 64 * 1024)
            w.write(headerComment(epochMs, zone)); w.write("\n")
            w.write(HEADER); w.write("\n")
            writer = w; file = f; tz = zone
            t0 = nowElapsedMs; lastRowMs = Long.MIN_VALUE; lastFlushMs = nowElapsedMs; rows = 0
            lux = Float.NaN; near = -1; gyro.fill(0f)
            f
        }.getOrNull()
    }

    /** 가속 샘플 한 개. 최대 50 Hz. [MAX_MS] 를 넘기면 스스로 멈추고 false. */
    fun onAccel(nowElapsedMs: Long, epochMs: Long, linear: Vec3, gravity: Vec3, rotation: Int): Boolean {
        val w = writer ?: return false
        if (nowElapsedMs - t0 > MAX_MS) { stop(); return false }
        if (lastRowMs != Long.MIN_VALUE && nowElapsedMs - lastRowMs < MIN_GAP_MS) return true
        lastRowMs = nowElapsedMs
        val ok = runCatching {
            w.write(formatRow(nowElapsedMs - t0, linear, gravity, gyro, lux, localHour(epochMs, tz), near, rotation, epochMs))
            w.write("\n")
            rows++
            if (nowElapsedMs - lastFlushMs >= FLUSH_MS) { w.flush(); lastFlushMs = nowElapsedMs }
        }.isSuccess
        if (!ok) stop()
        return ok
    }

    fun stop() {
        val w = writer ?: return
        writer = null
        runCatching { w.flush(); w.close() }
    }

    companion object {
        const val DIR = "rides"
        const val HEADER = "t_ms,lin_x,lin_y,lin_z,grav_x,grav_y,grav_z,gyro_x,gyro_y,gyro_z,lux,hour,prox_near,rotation,epoch_ms"
        const val MAX_MS = 3L * 60 * 60 * 1000
        const val KEEP = 5
        private const val MIN_GAP_MS = 19L
        private const val FLUSH_MS = 5000L
        val NAME_RE = Regex("ride_\\d{8}_\\d{6}\\.csv")

        fun fileName(epochMs: Long, zone: TimeZone): String =
            "ride_" + SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).apply { timeZone = zone }.format(Date(epochMs)) + ".csv"

        fun headerComment(epochMs: Long, zone: TimeZone): String =
            "# RideDots ride recording v1 · tz=${zone.id} · tz_offset_min=${zone.getOffset(epochMs) / 60000} · start_epoch_ms=$epochMs · device-coordinates"

        fun localHour(epochMs: Long, zone: TimeZone): Float {
            val local = epochMs + zone.getOffset(epochMs)
            return (Math.floorMod(local, 86_400_000L) / 3_600_000.0).toFloat()
        }

        private fun f3(v: Float) = if (v.isNaN()) "NaN" else String.format(Locale.US, "%.3f", v)

        fun formatRow(tMs: Long, lin: Vec3, grav: Vec3, gyro: FloatArray, lux: Float, hour: Float, near: Int, rotation: Int, epochMs: Long): String =
            listOf(tMs.toString(), f3(lin.x), f3(lin.y), f3(lin.z), f3(grav.x), f3(grav.y), f3(grav.z),
                f3(gyro[0]), f3(gyro[1]), f3(gyro[2]),
                if (lux.isNaN()) "NaN" else String.format(Locale.US, "%.1f", lux),
                String.format(Locale.US, "%.4f", hour), near.toString(), (rotation and 3).toString(), epochMs.toString()).joinToString(",")

        /** 기록 파일 목록(새것 먼저). */
        fun list(dir: File): List<File> =
            (dir.listFiles { f -> f.isFile && NAME_RE.matches(f.name) } ?: emptyArray()).sortedByDescending { it.name }

        /** 최근 [keep]개만 남기고 지운다. */
        fun prune(dir: File, keep: Int) { list(dir).drop(keep.coerceAtLeast(0)).forEach { it.delete() } }

        /** 모두 지운다. 지금 쓰는 중인 파일([exceptName])은 남긴다. */
        fun deleteAll(dir: File, exceptName: String? = null): Int = list(dir).filter { it.name != exceptName }.count { it.delete() }
    }
}
