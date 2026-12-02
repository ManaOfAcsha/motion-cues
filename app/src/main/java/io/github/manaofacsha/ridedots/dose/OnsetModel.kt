package io.github.manaofacsha.ridedots.dose

import io.github.manaofacsha.ridedots.i18n.T
import android.content.Context
import java.io.File
import java.util.Locale

/**
 * 나의 멀미 시작점 학습(v0.5.0).
 *
 * 탑승 중 '속 불편해요'를 누른 순간의 멀미 노출량(MotionDose)을 '시작점'으로 기록한다.
 * 끝까지 안 누른 탑승은 '그 노출량까지는 괜찮았다'(중도절단)로 쓴다.
 * 이 둘을 카플란-마이어 방식으로 합쳐, 노출량이 얼마일 때 불편해지는지를 사람마다 따로 추정한다.
 *
 * 왜 시간이 아니라 노출량인가: 같은 30분이라도 꼬불꼬불한 산길과 고속도로 직진은 흔들림이 전혀 다르다.
 * 멀미 발생률이 흔들림 세기와 노출 시간을 함께 반영한 노출량(MSDV)에 비례한다는 것이 ISO 2631-1 의 전제다.
 */
object OnsetModel {
    /** 개인 기준을 내기 위한 최소 '불편' 기록 수 */
    const val MIN_ONSETS = 3
    /** 미리 알림 = 이른 시작점(하위 25%)의 이 비율. 노출량 ∝ √시간이라 0.8 이면 시간으로는 약 64% 지점 */
    const val WARN_FRACTION = 0.8
    /** 30초 넘게 잰 탑승만(실수로 켠 것 제외). 불편 기록이 있으면 길이와 상관없이 쓴다. */
    const val MIN_MEASURED_SEC = 180.0

    data class Ride(
        val id: String,
        val startMs: Long,
        val measuredSec: Double,
        val dose: Double,
        val onsetDose: Double?,
        val onsetSec: Double?,
        val warnDose: Double?,
        val warnedSec: Double?,
    )

    data class Profile(
        val onsets: Int,
        val ridesUsed: Int,
        /** 하위 25% 시작점(이 노출량이면 4번 중 1번은 이미 불편했다) */
        val early: Double?,
        /** 중앙값 시작점 */
        val typical: Double?,
        /** 불편 기록들의 시작 시각 중앙값(분, 화면 표시용) */
        val typicalMinutes: Double?,
        /** 미리 알림을 띄울 노출량. 아직 기록이 부족하면 null */
        val warnDose: Double?,
        /** 미리 알림을 받은 탑승 수 / 그 뒤 불편 기록이 생긴 탑승 수 */
        val warned: Int,
        val warnedThenOnset: Int,
    ) {
        val ready: Boolean get() = warnDose != null
        /** 게이지 100% 기준 */
        val gaugeFull: Double? get() = typical ?: early
    }

    /** 카플란-마이어 생존 곡선에서 S(t) ≤ 1-p 가 처음 되는 t. 도달하지 못하면 null. */
    fun kmQuantile(events: List<Pair<Double, Boolean>>, p: Double): Double? {
        val sorted = events.sortedWith(compareBy<Pair<Double, Boolean>> { it.first }.thenBy { if (it.second) 0 else 1 })
        var atRisk = sorted.size
        var s = 1.0
        var i = 0
        while (i < sorted.size) {
            val t = sorted[i].first
            var d = 0; var c = 0
            while (i < sorted.size && sorted[i].first == t) { if (sorted[i].second) d++ else c++; i++ }
            if (d > 0) {
                s *= 1.0 - d.toDouble() / atRisk
                if (s <= 1.0 - p + 1e-12) return t
            }
            atRisk -= d + c
        }
        return null
    }

    fun profile(rides: List<Ride>): Profile {
        val used = rides.filter { it.onsetDose != null || it.measuredSec >= MIN_MEASURED_SEC }
        val events = used.map { r -> if (r.onsetDose != null) r.onsetDose to true else r.dose to false }
        val onsets = used.count { it.onsetDose != null }
        val early = if (onsets >= MIN_ONSETS) kmQuantile(events, 0.25) else null
        val typical = if (onsets >= MIN_ONSETS) kmQuantile(events, 0.5) else null
        val mins = used.mapNotNull { it.onsetSec?.div(60.0) }.sorted()
        val typMin = if (mins.isEmpty()) null else if (mins.size % 2 == 1) mins[mins.size / 2] else (mins[mins.size / 2 - 1] + mins[mins.size / 2]) / 2
        val warned = used.filter { it.warnedSec != null }
        return Profile(
            onsets = onsets,
            ridesUsed = used.size,
            early = early,
            typical = typical,
            typicalMinutes = typMin,
            warnDose = early?.let { it * WARN_FRACTION },
            warned = warned.size,
            warnedThenOnset = warned.count { it.onsetSec != null && it.onsetSec >= it.warnedSec!! },
        )
    }

    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v)
    private fun f2(v: Double) = String.format(Locale.US, "%.2f", v)

    /** 내 기록 탭 '나의 멀미 패턴' 한 문장 */
    fun headline(p: Profile): String = when {
        p.ridesUsed == 0 -> T.r("아직 기록이 없어요. 타다가 속이 불편해지면 알림의 '불편할 때 누르기'를 눌러 주세요. 3번 모이면 멀미가 오기 전에 미리 알려 드려요.",
            "No records yet. When you start to feel sick on a ride, tap 'I feel sick' in the notification. After 3 times, RideDots warns you before sickness sets in.")
        !p.ready -> T.r("배우는 중이에요. '불편할 때 누르기' ${p.onsets}/${MIN_ONSETS}번. 불편할 때만 누르면 돼요(괜찮았던 탑승도 기록에 쓰여요).",
            "Learning. 'I feel sick' ${p.onsets}/$MIN_ONSETS. Only tap it when you feel sick (rides where you felt fine count too).")
        p.typicalMinutes != null -> p.typicalMinutes.toInt().coerceAtLeast(1).let { m ->
            T.r("보통 ${m}분쯤 불편해져요(길이 험하면 더 일찍, 평탄하면 더 늦게). 흔들림이 그만큼 쌓이기 전에 미리 알려 드려요.",
                "You usually feel sick after about $m min (sooner on rough roads, later on smooth ones). RideDots warns you before that much motion builds up.")
        }
        else -> T.r("흔들림이 평소 불편해지던 만큼 쌓이기 전에 미리 알려 드려요.",
            "RideDots warns you before motion builds up to the level that usually makes you sick.")
    }

    fun details(p: Profile): List<String> = buildList {
        add(T.r("기록에 쓴 탑승 ${p.ridesUsed}번, 그중 '불편할 때 누르기' ${p.onsets}번", "Rides used: ${p.ridesUsed}, with 'I feel sick': ${p.onsets}"))
        p.early?.let { add(T.r("이른 시작점(4번 중 1번은 이미 불편): ${f2(it)}", "Early onset point (already sick 1 in 4 times): ${f2(it)}")) }
        p.warnDose?.let {
            val pct = (WARN_FRACTION * 100).toInt()
            add(T.r("미리 알림 기준: ${f2(it)} (이른 시작점의 $pct%)", "Early warning level: ${f2(it)} ($pct% of the early onset point)"))
        }
        if (p.warned > 0) add(T.r("미리 알림을 받은 탑승 ${p.warned}번 중 그 뒤 불편해진 탑승 ${p.warnedThenOnset}번",
            "Of ${p.warned} rides with an early warning, ${p.warnedThenOnset} turned sick afterward"))
        add(T.r("숫자는 흔들림 노출량이에요. 멀미를 잘 일으키는 느린 좌우, 앞뒤 흔들림을 쌓은 값이에요(ISO 2631-1 방식, 좌우 가중은 Donohew & Griffin 2004). 남과 비교하는 값이 아니고 내 탑승끼리 비교하는 눈금이에요.",
            "The numbers are motion exposure: accumulated slow side-to-side and front-to-back motion, the kind that most often causes sickness (ISO 2631-1 method, lateral weighting from Donohew & Griffin 2004). It's a scale for comparing your own rides, not for comparing with others."))
    }

    /** 탑승 중 게이지 문구. full 이 없으면(학습 중) 노출량만. */
    fun gaugeText(dose: Double, p: Profile, secondsToWarn: Double?): String {
        val full = p.gaugeFull
        if (full == null || !p.ready) return T.r("멀미 게이지 학습 중 ('불편할 때 누르기' ${p.onsets}/${MIN_ONSETS}), 지금 ${f2(dose)}",
            "Sickness gauge learning ('I feel sick' ${p.onsets}/$MIN_ONSETS), now ${f2(dose)}")
        val pct = (dose / full * 100).toInt().coerceIn(0, 199)
        val eta = when {
            secondsToWarn == null -> ""
            secondsToWarn <= 0.0 -> T.r(", 쉬어 갈 때예요", ", time for a break")
            secondsToWarn < 60 * 60 -> (secondsToWarn / 60).toInt().coerceAtLeast(1).let { m ->
                T.r(", 이대로면 약 ${m}분 뒤 미리 알림", ", early warning in about $m min at this rate")
            }
            else -> ""
        }
        return T.r("멀미 게이지 $pct%", "Sickness gauge $pct%") + eta
    }
}

/**
 * 멀미 시작점 기록(기기 안 CSV 하나). 연구 기록과 별개로 항상 남긴다 — 위치·식별자 없음, 노출량·시각뿐.
 * '내 패턴을 배워 미리 알려 주는' 기능 자체가 이 기록을 써야 동작하기 때문이다. 내 기록 탭에서 지울 수 있다.
 */
class DoseHistory(val file: File) {
    constructor(context: Context) : this(File(context.applicationContext.filesDir, FILE_NAME))

    fun append(r: OnsetModel.Ride) = synchronized(LOCK) {
        val rows = read().filter { it.id != r.id }.takeLast(MAX_ROWS - 1) + r
        val text = buildString {
            append(HEADER).append('\n')
            rows.forEach { append(line(it)).append('\n') }
        }
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }
    }

    fun read(): List<OnsetModel.Ride> = synchronized(LOCK) {
        if (!file.exists()) return@synchronized emptyList()
        val lines = runCatching { file.readLines() }.getOrDefault(emptyList()).filter { it.isNotBlank() }
        if (lines.size < 2) return@synchronized emptyList()
        val head = lines.first().split(",")
        lines.drop(1).mapNotNull { l ->
            val c = l.split(",")
            fun g(k: String) = c.getOrNull(head.indexOf(k))?.takeIf { it.isNotBlank() }
            runCatching {
                OnsetModel.Ride(
                    id = g("ride_id")!!, startMs = g("start_ms")!!.toLong(),
                    measuredSec = g("measured_s")!!.toDouble(), dose = g("dose")!!.toDouble(),
                    onsetDose = g("onset_dose")?.toDouble(), onsetSec = g("onset_s")?.toDouble(),
                    warnDose = g("warn_dose")?.toDouble(), warnedSec = g("warned_s")?.toDouble(),
                )
            }.getOrNull()
        }
    }

    fun clear() = synchronized(LOCK) { file.delete() }

    companion object {
        const val FILE_NAME = "ridedots_dose.csv"
        const val MAX_ROWS = 300
        private val LOCK = Any()
        const val HEADER = "ride_id,start_ms,measured_s,dose,onset_dose,onset_s,warn_dose,warned_s"
        private fun n(v: Double?) = v?.let { String.format(Locale.US, "%.4f", it) }.orEmpty()
        fun line(r: OnsetModel.Ride) = listOf(
            r.id, r.startMs.toString(), String.format(Locale.US, "%.1f", r.measuredSec), n(r.dose),
            n(r.onsetDose), r.onsetSec?.let { String.format(Locale.US, "%.0f", it) }.orEmpty(), n(r.warnDose),
            r.warnedSec?.let { String.format(Locale.US, "%.0f", it) }.orEmpty(),
        ).joinToString(",")
    }
}
