package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import java.util.Locale
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** 비교하는 완화법(밴딧의 팔). 모두 점 하나·설정 하나만 바꾼다 — 나머지는 사용자 설정 그대로. */
enum class Remedy(val id: String, private val labelKo: String, private val labelEn: String, private val shortKo: String, private val shortEn: String) {
    UNIFORM("uniform", "균일한 점(기본)", "Even dots (default)", "균일 점", "Even dots"),
    DEPTH("depth", "깊이 점(가까운 줄은 크고 빠르게, 먼 줄은 작고 느리게)", "Depth dots (near rows bigger and faster, far rows smaller and slower)", "깊이 점", "Depth dots"),
    HORIZON("horizon", "균일한 점과 수평선", "Even dots with horizon", "수평선", "Horizon"),
    EARLY("early", "균일한 점과 더 이른 미리 알림(호흡하기)", "Even dots with earlier warning (Breathe)", "이른 알림", "Early warning"),
    // v0.15.0 점이 움직이는 폭(민감도) 자체도 사람마다 찾는다. 근거 없이 정한 값이라(EFFICACY §2-1) 작게/크게를 함께 비교한다.
    GAIN_LOW("gain_low", "균일한 점, 움직임 작게(민감도 0.6배)", "Even dots, smaller motion (0.6x sensitivity)", "작게 움직임", "Less motion"),
    GAIN_HIGH("gain_high", "균일한 점, 움직임 크게(민감도 1.6배)", "Even dots, larger motion (1.6x sensitivity)", "크게 움직임", "More motion");

    /** 화면에 보이는 이름(언어에 따라) */
    val label: String get() = T.r(labelKo, labelEn)
    val short: String get() = T.r(shortKo, shortEn)

    companion object {
        /** 우리 점이 없던 탑승(연구 '점 숨김'·시스템 점) — 어느 팔에도 세지 않는다(레드팀 ML H3) */
        const val NONE_ID = "none"
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/**
 * 나에게 맞는 완화법 찾기(v0.8.0) — 톰슨 샘플링(베타-베르누이). 설계·한계: docs/AI.md.
 *
 * 탑승 하나의 '편안함' r(0..1) = 1 - 불편 정도:
 *  - '속 불편해요'나 이모지 '불편' = 1(불편), 이모지 '괜찮음' = 0, 이모지 '조금' = 0.5
 *  - 그 밖에는 수동 신호 중 가장 센 것의 신뢰도(최대 0.7), 신호도 없으면 0.
 * 그 탑승이 얼마나 '험했는지'로 무게를 준다(무게 = 노출량 / 평소 노출량, 0.2..1): 평탄한 길에서 편했던 건 근거가 약하다.
 * 팔마다 Beta(1+Σw·r, 1+Σw·(1-r)). 다음 탑승은 각 팔에서 하나씩 뽑아 가장 큰 팔(탐색과 활용을 저절로 나눈다).
 */
object Bandit {
    /** 추천을 말하려면 필요한 무게 합(대략 탑승 수)과 팔마다 최소 시도 */
    const val MIN_TOTAL = 8.0
    const val MIN_PER_ARM = 2.0
    /** '가장 편한 방법'이라고 말할 만큼 뚜렷한 기준(가장 나을 가능성) [설계 선택] */
    const val CLEAR_BEST = 0.7
    /** 이보다 적게 탄 방법은 숫자 옆에 '불확실' 표시 */
    const val FEW_RIDES = 8

    data class Arm(val remedy: Remedy, val a: Double, val b: Double, val rides: Int) {
        val mean: Double get() = a / (a + b)
        val weight: Double get() = a + b - 2.0
    }

    data class State(val arms: List<Arm>, val pBest: Map<Remedy, Double>) {
        val total: Double get() = arms.sumOf { it.weight }
        val learning: Boolean get() = total < MIN_TOTAL || arms.any { it.weight < MIN_PER_ARM }
        val best: Arm? get() = arms.maxByOrNull { pBest[it.remedy] ?: 0.0 }
    }

    /**
     * 한 탑승의 불편 정도(0..1)와 무게. 라벨·신호가 전혀 없고 짧은 탑승은 null(셈에 넣지 않음).
     * 무게 = 그 탑승의 '험한 정도'(분당 노출 에너지 ÷ 내 탑승 중앙값, 0.2..1) — 끝 노출량을 쓰면 일찍 불편해져 그만둔
     * 탑승이 가볍게 세어져 나쁜 방법이 덜 벌받는다(레드팀 ML H4). 확실한 불편(=1)은 줄이지 않는다.
     * 수동 신호는 미리 알림의 영향 밖에 있는 것만(이른 알림 팔이 알림 때문에 손해 보지 않게 — M1).
     */
    fun outcome(r: RideRecord, reliability: (Signal) -> Double, typicalRate: Double): Pair<Double, Double>? {
        if (r.endMin < 5 && r.onsetMin == null && r.quick == null) return null
        val discomfort = when {
            r.onsetMin != null || r.quick == 2 -> 1.0
            r.quick == 0 -> 0.0
            r.quick == 1 -> 0.5
            else -> r.usableSignals().maxOfOrNull { reliability(it.type) } ?: 0.0
        }
        val w0 = if (discomfort >= 1.0 || typicalRate <= 1e-9) 1.0 else (rate(r) / typicalRate).coerceIn(0.2, 1.0)
        // v0.15.0 검토 지적: 아무 응답도 없는 탑승을 '편했다'로 크게 세면 결과가 좋게 치우친다. 직접 답한 탑승만 온전히 센다.
        val labeled = r.onsetMin != null || r.quick != null
        return discomfort to (if (labeled) w0 else w0 * UNLABELED_WEIGHT)
    }

    /** 분당 노출 에너지(노출량² ÷ 분) */
    fun rate(r: RideRecord): Double { val m = r.minutes.lastOrNull() ?: return 0.0; return m.dose * m.dose / m.minute.coerceAtLeast(1) }

    /** 맞춤 찾기가 고르지 않은(사용자가 고른 설정 그대로인) 탑승의 무게 — 스스로 고른 날은 치우칠 수 있어 약하게 [설계 선택] */
    const val SELF_CHOSEN_WEIGHT = 0.3
    /** 직접 답(불편 기록·이모지)이 없는 탑승의 무게 [설계 선택] */
    const val UNLABELED_WEIGHT = 0.3
    /** 움직임 폭 팔의 민감도 배율 */
    const val GAIN_LOW_X = 0.6f
    const val GAIN_HIGH_X = 1.6f

    fun state(rides: List<RideRecord>, arms: List<Remedy>, reliability: (Signal) -> Double, seed: Long = 7L): State {
        val rates = rides.filter { it.endMin >= 5 && it.remedy != Remedy.NONE_ID }.map { rate(it) }.sorted()
        val typical = if (rates.isEmpty()) 0.0 else rates[rates.size / 2]
        val list = arms.map { arm ->
            var a = 1.0; var b = 1.0; var n = 0
            for (r in rides) {
                if (r.remedy != arm.id) continue
                val (d, w0) = outcome(r, reliability, typical) ?: continue
                val w = if (r.chosenByBandit) w0 else w0 * SELF_CHOSEN_WEIGHT
                a += w * (1 - d); b += w * d; n++
            }
            Arm(arm, a, b, n)
        }
        return State(list, pBest(list, Random(seed), 4000))
    }

    /** 각 팔이 '가장 편한 방법'일 확률(몬테카를로). */
    fun pBest(arms: List<Arm>, rnd: Random, draws: Int): Map<Remedy, Double> {
        val wins = IntArray(arms.size)
        repeat(draws) {
            var best = 0; var bv = -1.0
            arms.forEachIndexed { i, a -> val v = beta(rnd, a.a, a.b); if (v > bv) { bv = v; best = i } }
            wins[best]++
        }
        return arms.mapIndexed { i, a -> a.remedy to wins[i].toDouble() / draws }.toMap()
    }

    /** 톰슨 샘플링으로 다음 탑승의 완화법 하나. */
    fun choose(s: State, rnd: Random): Remedy = s.arms.maxByOrNull { beta(rnd, it.a, it.b) }!!.remedy

    // ---- 베타 표본: 감마 두 개(Marsaglia & Tsang 2000) ----
    fun beta(rnd: Random, a: Double, b: Double): Double { val x = gamma(rnd, a); val y = gamma(rnd, b); return x / (x + y) }

    fun gamma(rnd: Random, k: Double): Double {
        if (k < 1.0) return gamma(rnd, k + 1.0) * Math.pow(rnd.nextDouble().coerceAtLeast(1e-300), 1.0 / k)
        val d = k - 1.0 / 3.0; val c = 1.0 / sqrt(9.0 * d)
        while (true) {
            var x: Double; var v: Double
            do { x = normal(rnd); v = 1.0 + c * x } while (v <= 0)
            v = v * v * v
            val u = rnd.nextDouble()
            if (u < 1 - 0.0331 * x * x * x * x) return d * v
            if (ln(u.coerceAtLeast(1e-300)) < 0.5 * x * x + d * (1 - v + ln(v))) return d * v
        }
    }

    private fun normal(rnd: Random): Double {
        val u1 = rnd.nextDouble().coerceAtLeast(1e-300); val u2 = rnd.nextDouble()
        return sqrt(-2.0 * ln(u1)) * kotlin.math.cos(2 * Math.PI * u2)
    }

    private fun p(v: Double) = String.format(Locale.US, "%.0f%%", v * 100)

    /** '내 기록' 카드 한 문장 */
    fun headline(s: State, paused: String?): String = when {
        paused != null -> paused
        s.total < 1.0 -> T.r("아직 배우는 중이에요. 맞는 완화법 찾기를 켜면 탑승마다 완화법을 하나씩 바꿔 보며 나에게 편한 것을 찾아요.",
            "Still learning. Turn on What helps me and it tries a different remedy each ride to find what is most comfortable for you.")
        s.learning -> s.arms.sumOf { it.rides }.let { n -> T.r("아직 배우는 중이에요(탑승 ${n}번). 방법마다 몇 번씩 더 타 봐야 비교할 수 있어요.",
            "Still learning ($n rides). Each remedy needs a few more rides before they can be compared.") }
        else -> s.best!!.let { b ->
            val pb = s.pBest[b.remedy] ?: 0.0
            if (pb >= CLEAR_BEST) T.r("지금까지는 '${b.remedy.short}'이 나에게 가장 편한 방법일 가능성이 커요(${p(pb)}).",
                "So far, '${b.remedy.short}' is most likely the most comfortable for you (${p(pb)}).")
            else T.r("아직 뚜렷하지 않아요. 지금은 '${b.remedy.short}'이 조금 앞서요(가장 나을 가능성 ${p(pb)}). 더 타 보면 가려져요.",
                "Not clear yet. '${b.remedy.short}' is slightly ahead for now (${p(pb)} chance of being best). More rides will tell.")
        }
    }

    /** 근거 수치(방법마다) */
    fun details(s: State): List<String> = s.arms.map { a ->
        val best = p(s.pBest[a.remedy] ?: 0.0)
        T.r("${a.remedy.short}: ${a.rides}번, 편했던 정도 ${p(a.mean)}, 가장 나을 가능성 $best",
            "${a.remedy.short}: ${a.rides} rides, comfort ${p(a.mean)}, chance of being best $best") +
            if (a.rides < FEW_RIDES) T.r(" (탑승이 적어 불확실)", " (few rides, uncertain)") else ""
    } + T.r("편했던 정도는 '불편할 때 누르기', 이모지, 약한 신호로 짐작한 값이에요(험한 길일수록 크게 쳐요). 어떤 방법인지 알고 타기 때문에 기대 효과가 섞일 수 있어요 [추정].",
        "Comfort is a guess from 'I feel sick' taps, emoji and weak signals (rough roads count more). You know which remedy you're using, so expectations may affect results [estimate].")
}
