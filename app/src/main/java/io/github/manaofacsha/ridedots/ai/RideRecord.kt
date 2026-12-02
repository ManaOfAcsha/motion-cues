package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import java.io.File
import java.util.Locale

/**
 * 수동 신호(암묵적 데이터) 종류. 설문 없이 '불편했을지도'를 짐작하는 약한 단서들이다. 근거와 한계: docs/AI.md.
 * 어느 것도 멀미를 '감지'한다고 검증된 적이 없다 — 그래서 무게(신뢰도)를 낮게 시작하고,
 * 확실한 라벨('속 불편해요'·이모지)과 같이 나온 횟수로 사람마다 신뢰도를 고쳐 간다([SignalReliability]).
 */
enum class Signal(private val ko: String, private val en: String, val priorA: Double, val priorB: Double) {
    /** 호흡 도우미를 스스로 열었다('속 불편해요'로 연 것은 확실한 라벨이라 따로 센다) */
    BREATH("호흡하기를 열었어요", "Opened Breathe", 2.0, 2.0),
    /** 화면을 3분 넘게 보다가 끄고, 탈것 안에서 5분 넘게 다시 안 봤다(바깥 보기·눈 감기 = 흔한 대처) */
    SCREEN_AWAY("화면을 끄고 한동안 안 봤어요", "Turned the screen off for a while", 1.0, 4.0),
    /** 탈것에서 내리기 전에(탈것으로 인식된 채) 5분 넘게 탄 뒤 직접 끈 경우 */
    STOP_EARLY("타는 중에 점을 껐어요", "Turned dots off mid-ride", 1.0, 5.0);

    val label: String get() = T.r(ko, en)
}

data class SignalEvent(val type: Signal, val minute: Int)

/**
 * 탑승 하나의 기기 안 기록(예보·맞춤 학습용). 위치·식별자 없음 — 탑승 시작 시각, 1분 특징, 라벨뿐.
 * 연구 참여와 상관없이 기기 안에만 있고(밖으로 안 나감), '내 기록' 탭에서 지울 수 있다.
 */
data class RideRecord(
    val id: String,
    val startMs: Long,
    val startHour: Int,
    val endMin: Int,
    /** 확실한 불편: '속 불편해요'를 누른 때(분) */
    val onsetMin: Double? = null,
    /** 이모지 한 번: 0 괜찮음 · 1 조금 · 2 불편. 안 물었거나 안 답하면 null */
    val quick: Int? = null,
    val signals: List<SignalEvent> = emptyList(),
    /** 이번 탑승에 쓴 완화법([Remedy] id). 우리 점이 없던 탑승(연구 '점 숨김'·시스템 점)은 [Remedy.NONE] */
    val remedy: String = Remedy.UNIFORM.id,
    /** 맞춤 찾기가 고른 탑승인지(true) / 사용자가 고른 설정 그대로인지(false) */
    val chosenByBandit: Boolean = false,
    val minutes: List<Forecast.Minute> = emptyList(),
    /** 미리 알림을 띄운 때(분). 알림이 행동을 바꾸므로 라벨을 만들 때 고려한다(레드팀 ML H1·H2) */
    val warnedMin: Double? = null,
) {
    val doseEnd: Double get() = minutes.lastOrNull()?.dose ?: 0.0

    /**
     * 학습에 써도 되는 수동 신호: 미리 알림 뒤 [WARN_SHADOW_MIN]분 안의 신호는 뺀다 — 알림이 '바깥 보세요·호흡 도우미'를
     * 권했으니, 그 행동은 불편의 단서가 아니라 알림에 따른 것일 수 있다(예보가 자기 라벨을 만드는 순환 방지).
     */
    fun usableSignals(): List<SignalEvent> = signals.filter { s ->
        val w = warnedMin ?: return@filter true
        s.minute < w || s.minute > w + WARN_SHADOW_MIN
    }

    companion object { const val WARN_SHADOW_MIN = 15 }
}

/**
 * 기기 안 CSV 하나(`ridedots_ai.csv`). 첫 칸이 R(탑승) 또는 M(1분 기록).
 * 최근 [MAX_RIDES] 탑승만 남긴다.
 */
class AiStore(val file: File) {
    fun readAll(): List<RideRecord> = synchronized(LOCK) { parse(if (file.exists()) runCatching { file.readLines() }.getOrDefault(emptyList()) else emptyList()) }

    fun upsert(r: RideRecord) = synchronized(LOCK) {
        val all = readAll().filter { it.id != r.id && r.startMs - it.startMs <= MAX_AGE_MS } + r
        write(all.sortedBy { it.startMs }.takeLast(MAX_RIDES))
    }

    /** 이모지 답을 붙인다(없는 탑승이면 false). */
    fun setQuick(id: String, feel: Int): Boolean = synchronized(LOCK) {
        val all = readAll()
        val r = all.firstOrNull { it.id == id } ?: return@synchronized false
        write(all.map { if (it.id == id) r.copy(quick = feel.coerceIn(0, 2)) else it })
        true
    }

    fun clear() = synchronized(LOCK) { file.delete(); File(file.parentFile, file.name + ".tmp").delete() }

    private fun write(rides: List<RideRecord>) {
        val text = buildString { rides.forEach { r -> append(lines(r)) } }
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) { file.writeText(text); tmp.delete() }
        }
    }

    companion object {
        const val FILE_NAME = "ridedots_ai.csv"
        const val MAX_RIDES = 80
        /** 180일 넘은 탑승은 지운다(최소 보관 — 레드팀 개인정보) */
        const val MAX_AGE_MS = 180L * 86_400_000L
        private val LOCK = Any()
        private fun f(v: Double) = String.format(Locale.US, "%.4f", v)

        fun lines(r: RideRecord): String = buildString {
            append("R,").append(r.id).append(',').append(r.startMs).append(',').append(r.startHour).append(',').append(r.endMin).append(',')
                .append(r.onsetMin?.let { f(it) }.orEmpty()).append(',').append(r.quick?.toString().orEmpty()).append(',')
                .append(r.signals.joinToString(";") { "${it.type.name}:${it.minute}" }).append(',')
                .append(r.remedy).append(',').append(if (r.chosenByBandit) "1" else "0").append(',')
                .append(r.warnedMin?.let { f(it) }.orEmpty()).append('\n')
            for (m in r.minutes) {
                append("M,").append(r.id).append(',').append(m.minute).append(',').append(f(m.dose)).append(',').append(f(m.dose5)).append(',')
                    .append(f(m.lowFreq)).append(',').append(f(m.screen)).append(',').append(if (m.railBoat) "1" else "0").append('\n')
            }
        }

        fun parse(lines: List<String>): List<RideRecord> {
            val rides = linkedMapOf<String, RideRecord>()
            val mins = mutableMapOf<String, MutableList<Forecast.Minute>>()
            for (l in lines) {
                val c = l.split(',')
                runCatching {
                    when (c[0]) {
                        "R" -> rides[c[1]] = RideRecord(
                            id = c[1], startMs = c[2].toLong(), startHour = c[3].toInt(), endMin = c[4].toInt(),
                            onsetMin = c[5].toDoubleOrNull(), quick = c[6].toIntOrNull(),
                            signals = c[7].split(';').filter { it.isNotBlank() }.mapNotNull { s ->
                                val (t, mm) = s.split(':'); runCatching { SignalEvent(Signal.valueOf(t), mm.toInt()) }.getOrNull()
                            },
                            remedy = c.getOrNull(8)?.takeIf { it == Remedy.NONE_ID || Remedy.byId(it) != null } ?: Remedy.UNIFORM.id,
                            chosenByBandit = c.getOrNull(9) == "1",
                            warnedMin = c.getOrNull(10)?.toDoubleOrNull(),
                        )
                        "M" -> mins.getOrPut(c[1]) { mutableListOf() } += Forecast.Minute(
                            c[2].toInt(), c[3].toDouble(), c[4].toDouble(), c[5].toDouble(), c[6].toDouble(), c[7] == "1",
                        )
                        else -> {}
                    }
                }
            }
            return rides.values.map { it.copy(minutes = mins[it.id].orEmpty().sortedBy { m -> m.minute }) }
        }
    }
}

/**
 * 수동 신호의 신뢰도 = 베타 분포 평균. 신호가 있던 탑승에 확실한 라벨이 있으면 고친다:
 * '속 불편해요'가 신호 앞뒤 15분 안에 있었거나 이모지 '불편' → 맞음(a+1), 이모지 '괜찮음'이거나 불편 없이 끝났는데
 * 이모지 '조금'도 아님 → 틀림(b+1). 확실한 라벨이 없는 탑승은 셈에 넣지 않는다(순환 학습 방지).
 * 무게 상한 [CAP]: 약한 신호가 '속 불편해요'만큼 세지 않게.
 */
object SignalReliability {
    const val CAP = 0.7

    data class Stat(val a: Double, val b: Double) { val mean: Double get() = (a / (a + b)).coerceAtMost(CAP); val n: Int get() = (a + b).toInt() }

    fun estimate(rides: List<RideRecord>): Map<Signal, Stat> = Signal.entries.associateWith { s ->
        var a = s.priorA; var b = s.priorB
        for (r in rides) {
            val ev = r.usableSignals().firstOrNull { it.type == s } ?: continue
            val hit = (r.onsetMin != null && kotlin.math.abs(r.onsetMin - ev.minute) <= 15) || r.quick == 2
            val miss = !hit && (r.quick == 0 || (r.onsetMin == null && r.quick != null && r.quick != 1))
            if (hit) a += 1 else if (miss) b += 1
        }
        Stat(a, b)
    }

    fun weightFn(rides: List<RideRecord>): (Signal) -> Double { val e = estimate(rides); return { e[it]?.mean ?: 0.0 } }
}
