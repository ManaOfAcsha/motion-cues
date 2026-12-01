package io.github.manaofacsha.ridedots.research

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 연구 기록(사용자가 '연구 기록'을 켠 경우에만). 앱 내부 저장소의 CSV 한 개.
 * 위치·연락처·기기 식별자 등 개인정보는 기록하지 않는다. 세션 ID 는 무작위 값.
 *
 * v0.2.0: 열 이름(헤더) 기준으로 읽고 쓴다. 예전 버전(v0.1.0) 파일도 열 이름으로 옮겨 담으므로
 * 열이 늘어나도 값이 엉뚱한 열로 들어가지 않는다. 쓰기는 임시 파일 → 이름 바꾸기(실패 시 직접 덮어쓰기).
 * 안드로이드 Context 없이 File 만으로도 쓸 수 있어 JVM 단위 테스트가 가능하다.
 */
class SessionLog(val file: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, FILE_NAME))

    data class Session(
        val id: String,
        val startMs: Long,
        val endMs: Long,
        /** cues_on | cues_off | cues_failed(점을 보이려 했지만 오버레이를 못 띄움) */
        val condition: String,
        /** random_block | manual */
        val assignment: String,
        val scheduleIndex: Int,
        val overlayOk: Boolean,
        val preset: String,
        val dotSizeDp: Int,
        val dotCount: Int,
        val opacityPct: Int,
        val sensitivityPct: Int,
        val autoHide: Boolean,
        val cutoffHz: Float,
        /** 인공 수평선 켬(v0.4.0, schema 4) */
        val horizon: Boolean = false,
        val settingsChanged: Boolean,
        val sensorSource: String,   // linear+gravity | accel_fallback
        val gyroGuard: Boolean,
        /** v0.2.2 센서 감시견: 멈춤 감지 횟수 / 재등록으로도 안 살아난 횟수 / 다시 살아난 횟수 */
        val sensorStalls: Int = 0,
        val sensorFailures: Int = 0,
        val sensorRecoveries: Int = 0,
        val samples: Long,
        val meanAcc: Float,
        val p95Acc: Float,
        val maxAcc: Float,
        val movingFraction: Float,
        val visibleFraction: Float,
        val screenOffSec: Long,
        /**
         * user | interrupted(앱이 강제 종료됨 — 다음 실행 때 복구) | overlay_lost(도중에 권한이 꺼짐)
         * | system(시스템이 서비스를 끝냄) | short(30초 미만 — 설문 없음, v0.2.2부터 기록)
         */
        val endReason: String,
        val appVersion: String,
        /** v0.5.0(schema 5) 멀미 노출량(수평 가중 MSDV)·잰 시간·'속 불편해요' 시점·미리 알림 시점(탑승 시작부터 초) */
        val dose: Double? = null,
        val doseMeasuredSec: Long? = null,
        val onsetDose: Double? = null,
        val onsetSec: Long? = null,
        val warnedSec: Long? = null,
        /** v0.6.0(schema 6) 상황 인식: 상황별 초(도로·철도·배·걷기·멈춤·모름), 자동 맞춤이 켜졌던 초 */
        val ctxSec: Map<String, Long> = emptyMap(),
        val autoAdjustedSec: Long? = null,
        /** v0.7.0(schema 7) 연구 참여용 흔들림 요약: 0.1~0.5 Hz 좌우·앞뒤 MSDV, 0.1 Hz 아래 평균 제곱, 폰 기울기 중앙값(도) */
        val msdvLat: Double? = null,
        val msdvLon: Double? = null,
        val lowFreqEnergy: Double? = null,
        val pitchMedDeg: Int? = null,
        /** v0.8.0(schema 8) 설문 없는 지표: 이모지(0 괜찮음·1 조금·2 불편), 수동 신호 무게(0..0.7)·첫 신호 시각, 점 모양·완화법, 화면 연속 사용 최장, 탑승 중 직접 끔 */
        val quickFeel: Int? = null,
        val weakScore: Double? = null,
        val firstWeakSec: Long? = null,
        val dotStyle: String = "",
        val remedy: String = "",
        val longestUseSec: Long? = null,
        val stoppedInVehicle: Boolean? = null,
    ) {
        fun toRow(): Map<String, String> {
            val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
            fun f3(v: Float) = "%.3f".format(Locale.US, v)
            return mapOf(
                "session_id" to id,
                "start_local" to fmt.format(Date(startMs)),
                "end_local" to fmt.format(Date(endMs)),
                "duration_s" to ((endMs - startMs) / 1000).toString(),
                "condition" to condition,
                "assignment" to assignment,
                "schedule_index" to if (scheduleIndex > 0) scheduleIndex.toString() else "",
                "overlay_ok" to if (overlayOk) "1" else "0",
                "preset" to preset,
                "dot_size_dp" to dotSizeDp.toString(),
                "dot_count" to dotCount.toString(),
                "opacity_pct" to opacityPct.toString(),
                "sensitivity_pct" to sensitivityPct.toString(),
                "auto_hide" to if (autoHide) "1" else "0",
                "cutoff_hz" to "%.1f".format(Locale.US, cutoffHz),
                "horizon" to if (horizon) "1" else "0",
                "settings_changed" to if (settingsChanged) "1" else "0",
                "sensor_source" to sensorSource,
                "gyro_guard" to if (gyroGuard) "1" else "0",
                "sensor_stalls" to sensorStalls.toString(),
                "sensor_failures" to sensorFailures.toString(),
                "sensor_recoveries" to sensorRecoveries.toString(),
                "samples" to samples.toString(),
                "mean_horiz_acc_ms2" to f3(meanAcc),
                "p95_horiz_acc_ms2" to f3(p95Acc),
                "max_horiz_acc_ms2" to f3(maxAcc),
                "moving_fraction" to f3(movingFraction),
                "visible_fraction" to f3(visibleFraction),
                "screen_off_s" to screenOffSec.toString(),
                "end_reason" to endReason,
                "app_version" to appVersion,
                "schema" to SCHEMA.toString(),
                "dose_msdv" to (dose?.let { "%.3f".format(Locale.US, it) } ?: ""),
                "dose_measured_s" to (doseMeasuredSec?.toString() ?: ""),
                "onset_dose" to (onsetDose?.let { "%.3f".format(Locale.US, it) } ?: ""),
                "onset_s" to (onsetSec?.toString() ?: ""),
                "warned_s" to (warnedSec?.toString() ?: ""),
                "ctx_road_s" to (ctxSec["ROAD"]?.toString() ?: ""),
                "ctx_rail_s" to (ctxSec["RAIL"]?.toString() ?: ""),
                "ctx_boat_s" to (ctxSec["BOAT"]?.toString() ?: ""),
                "ctx_walk_s" to (ctxSec["WALKING"]?.toString() ?: ""),
                "ctx_still_s" to (ctxSec["STILL"]?.toString() ?: ""),
                "ctx_unknown_s" to (ctxSec["UNKNOWN"]?.toString() ?: ""),
                "auto_adjusted_s" to (autoAdjustedSec?.toString() ?: ""),
                "msdv_lat" to (msdvLat?.let { "%.3f".format(Locale.US, it) } ?: ""),
                "msdv_lon" to (msdvLon?.let { "%.3f".format(Locale.US, it) } ?: ""),
                "lowfreq_energy" to (lowFreqEnergy?.let { "%.5f".format(Locale.US, it) } ?: ""),
                "phone_pitch_med" to (pitchMedDeg?.toString() ?: ""),
                "quick_feel" to (quickFeel?.toString() ?: ""),
                "weak_score" to (weakScore?.let { "%.2f".format(Locale.US, it) } ?: ""),
                "first_weak_s" to (firstWeakSec?.toString() ?: ""),
                "dot_style" to dotStyle,
                "remedy" to remedy,
                "longest_use_s" to (longestUseSec?.toString() ?: ""),
                "stopped_in_vehicle" to (stoppedInVehicle?.let { if (it) "1" else "0" } ?: ""),
            )
        }
    }

    fun append(s: Session) = appendRow(s.toRow())

    fun appendRow(row: Map<String, String>) = synchronized(LOCK) {
        val rows = readRows().toMutableList()
        val id = row["session_id"]
        if (id != null && rows.any { it["session_id"] == id }) return@synchronized
        rows += row
        write(rows)
    }

    /** 탑승 후 설문 결과를 해당 세션 줄에 채운다. 못 찾으면 false. */
    fun fillSurvey(
        id: String, rideType: String, screenUse: String, miscMax: Int, miscEnd: Int, surveyMs: Long,
        seatDir: String = "",
    ): Boolean = synchronized(LOCK) {
        val rows = readRows().map { it.toMutableMap() }
        val r = rows.firstOrNull { it["session_id"] == id } ?: return@synchronized false
        r["ride_type"] = rideType
        r["screen_use"] = screenUse
        r["misc_max"] = miscMax.toString()
        r["misc_end"] = miscEnd.toString()
        if (seatDir.isNotEmpty()) r["seat_dir"] = seatDir
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        r["survey_local"] = fmt.format(Date(surveyMs))
        // 탑승이 끝나고 몇 초 뒤 답했는지(오래 지난 '끝날 때 멀미' 답은 기억 편향이 크다).
        r["survey_delay_s"] = runCatching { ((surveyMs - fmt.parse(r["end_local"].orEmpty())!!.time) / 1000).toString() }.getOrDefault("")
        write(rows)
    }

    /** v0.8.0 이모지 한 번 답을 해당 세션 줄에 채운다. 못 찾으면 false. */
    fun fillQuick(id: String, feel: Int): Boolean = synchronized(LOCK) {
        val rows = readRows().map { it.toMutableMap() }
        val r = rows.firstOrNull { it["session_id"] == id } ?: return@synchronized false
        r["quick_feel"] = feel.coerceIn(0, 2).toString()
        write(rows)
    }

    fun rowOf(id: String): Map<String, String>? = synchronized(LOCK) { readRows().firstOrNull { it["session_id"] == id } }

    fun startOf(id: String): String? = synchronized(LOCK) {
        readRows().firstOrNull { it["session_id"] == id }?.get("start_local")
    }

    fun count(): Int = synchronized(LOCK) { readRows().size }

    fun clear() = synchronized(LOCK) {
        file.delete()
        tmpFile().delete()
    }

    /** 열 이름으로 읽은 행들. 예전 헤더 파일도 열 이름으로 옮겨 담는다. */
    fun readRows(): List<Map<String, String>> {
        if (!file.exists()) return emptyList()
        val lines = file.readLines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val header = lines.first().split(",")
        return lines.drop(1).map { line ->
            val cells = line.split(",")
            header.indices.associate { i -> header[i] to cells.getOrElse(i) { "" } }
        }
    }

    private fun tmpFile() = File(file.parentFile, file.name + ".tmp")

    private fun write(rows: List<Map<String, String>>): Boolean {
        val text = buildString {
            append(HEADER).append('\n')
            rows.forEach { append(toLine(it)).append('\n') }
        }
        val tmp = tmpFile()
        return try {
            tmp.writeText(text)
            if (!tmp.renameTo(file)) {
                file.writeText(text)
                tmp.delete()
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    companion object {
        const val FILE_NAME = "ridedots_sessions.csv"
        const val SCHEMA = 8
        private val LOCK = Any()

        val COLS = listOf(
            "session_id", "start_local", "end_local", "duration_s",
            "condition", "assignment", "schedule_index", "overlay_ok",
            "preset", "dot_size_dp", "dot_count", "opacity_pct", "sensitivity_pct", "auto_hide", "cutoff_hz",
            "settings_changed", "sensor_source", "gyro_guard",
            "sensor_stalls", "sensor_failures", "sensor_recoveries", "samples",
            "mean_horiz_acc_ms2", "p95_horiz_acc_ms2", "max_horiz_acc_ms2",
            "moving_fraction", "visible_fraction", "screen_off_s", "end_reason",
            "ride_type", "screen_use", "misc_max", "misc_end", "survey_local", "survey_delay_s",
            "app_version", "schema",
            // v0.4.0(schema 4): 새 열은 맨 끝에만 붙인다 — 옛 버전이 중간 저장한 줄(openSessionRow)을 위치로 읽어도 밀리지 않게.
            "horizon",
            // v0.5.0(schema 5): 멀미 게이지
            "dose_msdv", "dose_measured_s", "onset_dose", "onset_s", "warned_s",
            // v0.6.0(schema 6): 상황 인식
            "ctx_road_s", "ctx_rail_s", "ctx_boat_s", "ctx_walk_s", "ctx_still_s", "ctx_unknown_s", "auto_adjusted_s",
            // v0.7.0(schema 7): 연구 참여용 흔들림 요약 + 앉은 방향(설문)
            "msdv_lat", "msdv_lon", "lowfreq_energy", "phone_pitch_med", "seat_dir",
            // v0.8.0(schema 8): 설문 없이 쓰는 지표(이모지·수동 신호·화면 사용)와 점 모양·완화법
            "quick_feel", "weak_score", "first_weak_s", "dot_style", "remedy", "longest_use_s", "stopped_in_vehicle",
        )
        val HEADER = COLS.joinToString(",")

        /** 값 안의 쉼표·줄바꿈·따옴표를 없애 CSV 를 깨지 않게 한다(우리 값에는 원래 들어가지 않음). */
        fun clean(v: String?): String = v.orEmpty().replace(Regex("[,\"\\r\\n]"), " ").trim()

        fun toLine(row: Map<String, String>): String = COLS.joinToString(",") { clean(row[it]) }

        fun fromLine(line: String): Map<String, String> {
            val cells = line.split(",")
            return COLS.indices.associate { i -> COLS[i] to cells.getOrElse(i) { "" } }
        }
    }
}
