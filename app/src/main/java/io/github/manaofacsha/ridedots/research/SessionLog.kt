package io.github.manaofacsha.ridedots.research

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 연구 기록(사용자가 '연구 기록'을 켠 경우에만). 앱 내부 저장소의 CSV 한 개.
 * 위치·연락처·기기 식별자 등 개인정보는 기록하지 않는다. 세션 ID 는 무작위 값.
 */
class SessionLog(context: Context) {
    val file = File(context.applicationContext.filesDir, FILE_NAME)

    data class Session(
        val id: String,
        val startMs: Long,
        val endMs: Long,
        val condition: String,      // cues_on | cues_off
        val dotSizeDp: Int,
        val dotCount: Int,
        val opacityPct: Int,
        val sensitivityPct: Int,
        val autoHide: Boolean,
        val sensorSource: String,   // linear+gravity | accel_fallback
        val samples: Long,
        val meanAcc: Float,
        val p95Acc: Float,
        val maxAcc: Float,
        val movingFraction: Float,
        val appVersion: String,
    )

    @Synchronized
    fun append(s: Session) {
        val lines = readLines().ifEmpty { listOf(HEADER) }.toMutableList()
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US)
        lines += listOf(
            s.id, fmt.format(Date(s.startMs)), fmt.format(Date(s.endMs)),
            ((s.endMs - s.startMs) / 1000).toString(), s.condition,
            s.dotSizeDp.toString(), s.dotCount.toString(), s.opacityPct.toString(), s.sensitivityPct.toString(),
            if (s.autoHide) "1" else "0", s.sensorSource, s.samples.toString(),
            "%.3f".format(Locale.US, s.meanAcc), "%.3f".format(Locale.US, s.p95Acc),
            "%.3f".format(Locale.US, s.maxAcc), "%.3f".format(Locale.US, s.movingFraction),
            "", "", "", "", s.appVersion,
        ).joinToString(",")
        write(lines)
    }

    /** 탑승 후 설문 결과를 해당 세션 줄에 채운다. */
    @Synchronized
    fun fillSurvey(id: String, rideType: String, screenUse: String, miscMax: Int, miscEnd: Int): Boolean {
        val lines = readLines().toMutableList()
        val idx = lines.indexOfFirst { it.startsWith("$id,") }
        if (idx < 0) return false
        val cols = lines[idx].split(",").toMutableList()
        while (cols.size < COLS.size) cols += ""
        cols[COLS.indexOf("ride_type")] = rideType
        cols[COLS.indexOf("screen_use")] = screenUse
        cols[COLS.indexOf("misc_max")] = miscMax.toString()
        cols[COLS.indexOf("misc_end")] = miscEnd.toString()
        lines[idx] = cols.joinToString(",")
        write(lines)
        return true
    }

    fun count(): Int = (readLines().size - 1).coerceAtLeast(0)

    @Synchronized
    fun clear() { file.delete() }

    private fun readLines(): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    private fun write(lines: List<String>) {
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(lines.joinToString("\n", postfix = "\n"))
        tmp.renameTo(file)
    }

    companion object {
        const val FILE_NAME = "ridedots_sessions.csv"
        val COLS = listOf(
            "session_id", "start_local", "end_local", "duration_s", "condition",
            "dot_size_dp", "dot_count", "opacity_pct", "sensitivity_pct", "auto_hide",
            "sensor_source", "samples", "mean_horiz_acc_ms2", "p95_horiz_acc_ms2",
            "max_horiz_acc_ms2", "moving_fraction",
            "ride_type", "screen_use", "misc_max", "misc_end", "app_version",
        )
        val HEADER = COLS.joinToString(",")
    }
}
