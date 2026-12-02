package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import java.util.Locale
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * 나만의 멀미 예보(v0.8.0) — 기기 안에서 배우는 작은 베이즈 로지스틱 회귀. 설계: docs/AI.md.
 *
 * 묻는 것: "지금부터 [HORIZON_MIN]분 안에 '속 불편해요'가 나올 확률".
 * - 처음에는 문헌을 바탕으로 정한 사전값(population prior)으로 시작한다(값은 [추정] — docs/AI.md 표).
 * - 탑승이 끝날 때마다 지금까지의 1분 단위 기록 전체로 베이즈 로지스틱 회귀를 다시 맞춘다(라플라스 근사, 공분산 전체).
 *   가중치마다 '얼마나 확실한지'를 같이 들고 있어, 기록이 적을 때는 사전값 쪽에 머문다.
 * - 라벨: '속 불편해요'(확실한 라벨, 무게 1) + 수동 신호(약한 라벨 — 화면 끄고 오래 안 봄 등, 무게는 신호별 신뢰도)
 *   + 가끔 받는 이모지 한 번(괜찮음 = 확실한 '안 불편', 불편 = 끝 무렵 약한 양성).
 * - 같은 탑승의 1분 기록들은 서로 비슷해서(독립이 아님) 1분 하나를 [MINUTE_WEIGHT] 개분으로만 센다 — 과신 방지.
 * - 예측은 가중치 불확실성을 반영한 확률(프로빗 근사)이라, 모르는 상황에서는 50% 쪽이 아니라 '덜 확신'한 값이 나온다.
 *
 * 안드로이드 의존 없음(JVM 테스트 대상). 클라우드·외부 라이브러리 없음.
 */
object Forecast {
    const val HORIZON_MIN = 10
    /** 같은 탑승 안 1분 기록 하나의 무게(연속한 분끼리 상관이 커서 약 3~4분이 독립 관측 하나쯤이라고 본다) [설계 선택] */
    const val MINUTE_WEIGHT = 0.3
    /** 흔들림 노출량 눈금: 이 값(MSDV, m/s^1.5)을 1로 본다. 합성 시내 주행 30분 ≈ 5~20(MotionDoseTest) [추정] */
    const val DOSE_REF = 8.0
    /** 최근 5분 노출량 눈금 */
    const val DOSE5_REF = 3.0
    /** 예보 단계 경계 */
    const val CAUTION_P = 0.2
    const val SOON_P = 0.5
    /** '내 기록으로 배웠다'고 말하려면 필요한 라벨 있는 탑승 수(이전에는 사전값 위주라고 밝힌다) */
    const val MIN_RIDES = 3

    val NAMES = listOf("bias", "dose", "dose5", "lowfreq", "minutes", "screen", "night", "railboat")

    /**
     * 사전값(평균, 분산). 근거: docs/AI.md '사전값 표'.
     * - 노출량이 쌓일수록(Lawther & Griffin 1987, ISO 2631-1), 최근에 빨리 쌓일수록 위험이 커진다.
     * - 화면을 보고 있으면(읽기·영상) 위험이 커진다(Kuiper 등 2018 — 낮은 화면 위치에서 멀미 증가).
     * - 느린 출렁임(0.1 Hz 아래 비율)은 약하게 +, 밤·기차/배는 근거가 약해 0 근처에 넓은 분산.
     * 결과: 노출 0·탑승 직후 ≈ 3%, 노출량 = 눈금(8)·최근 5분 3·화면 보는 중 ≈ 40%.
     */
    val PRIOR_MEAN = doubleArrayOf(-3.5, 2.0, 0.8, 0.4, 0.2, 0.6, 0.0, 0.0)
    val PRIOR_VAR = doubleArrayOf(1.0, 0.5, 0.3, 0.3, 0.2, 0.3, 0.2, 0.3)

    /** 1분마다 남기는 특징(기기 안 기록 한 줄). */
    data class Minute(
        /** 탑승 시작부터 분 */
        val minute: Int,
        /** 누적 노출량 MSDV */
        val dose: Double,
        /** 최근 5분 동안 쌓인 노출량(√Δ에너지) */
        val dose5: Double,
        /** 0.1 Hz 아래 느린 출렁임 비율 0..1 */
        val lowFreq: Double,
        /** 최근 5분 화면 켜짐 비율 0..1 */
        val screen: Double,
        /** 기차·배로 인식된 분인지 */
        val railBoat: Boolean = false,
    )

    fun features(m: Minute, startHour: Int): DoubleArray = doubleArrayOf(
        1.0,
        m.dose / DOSE_REF,
        m.dose5 / DOSE5_REF,
        m.lowFreq.coerceIn(0.0, 1.0),
        m.minute / 30.0,
        m.screen.coerceIn(0.0, 1.0),
        if (startHour >= 21 || startHour < 6) 1.0 else 0.0,
        if (m.railBoat) 1.0 else 0.0,
    )

    /** 학습 예시 하나: 특징, 목표(0..1, 약한 라벨은 중간값), 무게. */
    data class Example(val x: DoubleArray, val y: Double, val w: Double)

    /**
     * 가우스 사후분포(평균 m, 공분산 cov) — 라플라스 근사. 가중치가 8개뿐이라 공분산 전체(8×8)를 그대로 쓴다.
     * (처음엔 대각 근사의 온라인 갱신을 썼는데, 모의 실험에서 예보가 너무 극단으로 치우쳤다 — 연속한 분끼리의 상관을
     *  대각 근사가 놓쳐서. 그래서 탑승이 끝날 때마다 모든 기록으로 다시 맞춘다. 탑승 80번이어도 폰에서 수십 ms.)
     */
    class Model(val m: DoubleArray = PRIOR_MEAN.copyOf(), val cov: Array<DoubleArray> = Array(PRIOR_VAR.size) { i -> DoubleArray(PRIOR_VAR.size) { j -> if (i == j) PRIOR_VAR[i] else 0.0 } }) {
        /** 가중치 불확실성까지 반영한 확률(프로빗 근사: σ(μ/√(1+πs²/8))). */
        fun predict(x: DoubleArray): Double {
            var mu = 0.0; var s2 = 0.0
            for (i in x.indices) { mu += m[i] * x[i]; for (j in x.indices) s2 += x[i] * cov[i][j] * x[j] }
            return sigmoid(mu / sqrt(1.0 + PI * s2.coerceAtLeast(0.0) / 8.0))
        }

        /** 평균 가중치만 쓴 확률(설명용) */
        fun predictMean(x: DoubleArray): Double = sigmoid(x.indices.sumOf { m[it] * x[it] })

        companion object {
            /**
             * 사전(문헌값) + 예시 전체로 사후 최빈값을 뉴턴법으로 찾고, 그 점의 헤시안 역행렬을 공분산으로(라플라스).
             * [start] 는 시작점(앞선 결과로 빨리 수렴).
             */
            fun fit(examples: List<Example>, start: DoubleArray = PRIOR_MEAN): Model {
                val n = PRIOR_MEAN.size
                val w = start.copyOf()
                var h = Array(n) { DoubleArray(n) }
                for (iter in 0 until 50) {
                    val g = DoubleArray(n) { i -> (w[i] - PRIOR_MEAN[i]) / PRIOR_VAR[i] }
                    h = Array(n) { i -> DoubleArray(n) { j -> if (i == j) 1.0 / PRIOR_VAR[i] else 0.0 } }
                    for (e in examples) {
                        var z = 0.0; for (i in 0 until n) z += w[i] * e.x[i]
                        val p = sigmoid(z)
                        val c = e.w * p * (1 - p)
                        for (i in 0 until n) {
                            g[i] += e.w * (p - e.y) * e.x[i]
                            if (e.x[i] != 0.0) for (j in 0 until n) h[i][j] += c * e.x[i] * e.x[j]
                        }
                    }
                    val d = solve(h, g)
                    var step = 0.0
                    for (i in 0 until n) { w[i] -= d[i]; step = maxOf(step, kotlin.math.abs(d[i])) }
                    if (step < 1e-7) break
                }
                // 숫자가 깨지면(기록 한 줄이 이상해도) 이전 상태를 지킨다 — NaN 이면 예보가 늘 '맑음'으로 굳는다(레드팀 ML L2).
                val cov = invert(h)
                if (w.any { !it.isFinite() } || cov.any { row -> row.any { !it.isFinite() } }) return Model(start.copyOf())
                return Model(w, cov)
            }

            /** 가우스 소거(부분 피벗). 대칭 양정치라 안정적이다. */
            fun solve(a0: Array<DoubleArray>, b0: DoubleArray): DoubleArray {
                val n = b0.size
                val a = Array(n) { a0[it].copyOf() }; val b = b0.copyOf()
                for (c in 0 until n) {
                    var piv = c
                    for (r in c + 1 until n) if (kotlin.math.abs(a[r][c]) > kotlin.math.abs(a[piv][c])) piv = r
                    val t = a[c]; a[c] = a[piv]; a[piv] = t
                    val tb = b[c]; b[c] = b[piv]; b[piv] = tb
                    for (r in c + 1 until n) {
                        val f = a[r][c] / a[c][c]
                        if (f == 0.0) continue
                        for (k in c until n) a[r][k] -= f * a[c][k]
                        b[r] -= f * b[c]
                    }
                }
                val x = DoubleArray(n)
                for (r in n - 1 downTo 0) {
                    var sum = b[r]
                    for (k in r + 1 until n) sum -= a[r][k] * x[k]
                    x[r] = sum / a[r][r]
                }
                return x
            }

            fun invert(a: Array<DoubleArray>): Array<DoubleArray> {
                val n = a.size
                val cols = (0 until n).map { j -> solve(a, DoubleArray(n) { if (it == j) 1.0 else 0.0 }) }
                return Array(n) { i -> DoubleArray(n) { j -> cols[j][i] } }
            }
        }
    }

    fun sigmoid(z: Double) = 1.0 / (1.0 + exp(-z.coerceIn(-30.0, 30.0)))

    /**
     * 탑승 하나를 학습 예시로 바꾼다.
     * - 확실한 불편(onset)이 있으면: 그 시각 전 분들 중 [HORIZON_MIN]분 안이면 1, 그보다 앞이면 0. 불편 뒤는 쓰지 않는다.
     * - 불편 기록이 없으면: 0(다음 10분 안에 불편 없음). 끝나기 [HORIZON_MIN]분 안쪽은 본 만큼만 무게(중도절단).
     *   단 이모지 '괜찮음'이면 끝까지 0 으로 쓴다.
     * - 약한 신호(시각 t, 신뢰도 r)가 있고 확실한 불편이 없으면: t 앞 [HORIZON_MIN]분 = 목표 r, 그보다 앞 = 0, t 뒤는 안 씀.
     * - 이모지 '불편'인데 시각을 모르면: 마지막 [HORIZON_MIN]분 = 목표 [QUICK_BAD_TARGET].
     */
    fun examples(r: RideRecord, reliability: (Signal) -> Double): List<Example> {
        val out = mutableListOf<Example>()
        val onset = r.onsetMin
        val good = r.quick == 0
        // 수동 신호: 알림 영향 밖 + '화면 끄고 안 봄'은 예보 학습에선 뺀다 — 그 신호의 조건(직전 3분 화면 사용)이
        // 특징 'screen'과 겹쳐 그 가중치를 저절로 부풀린다(레드팀 ML M4). 맞춤 찾기·효과 줄에서는 쓴다.
        val weak = if (onset == null && !good && r.quick != 2) r.usableSignals().filter { it.type != Signal.SCREEN_AWAY }
            .map { it to reliability(it.type) }.filter { it.second > 0.0 }.minByOrNull { it.first.minute } else null
        // 미리 알림을 받고 불편 없이 끝났다면, 알림이 행동을 바꿨을 수 있다 → '괜찮았음'은 알림 때까지만 확인된 것으로(중도절단).
        val obsEnd = if (onset == null && r.warnedMin != null) minOf(r.endMin.toDouble(), r.warnedMin) else r.endMin.toDouble()
        for (mm in r.minutes) {
            val x = features(mm, r.startHour)
            if (x.any { !it.isFinite() }) continue
            val t = mm.minute.toDouble()
            when {
                onset != null -> {
                    if (t >= onset) continue
                    out += Example(x, if (onset - t <= HORIZON_MIN) 1.0 else 0.0, MINUTE_WEIGHT)
                }
                weak != null -> {
                    val (s, rel) = weak
                    if (t >= s.minute) continue
                    out += if (s.minute - t <= HORIZON_MIN) Example(x, rel, MINUTE_WEIGHT) else Example(x, 0.0, MINUTE_WEIGHT)
                }
                r.quick == 2 -> {
                    if (r.warnedMin != null && t >= r.warnedMin) continue
                    out += if (r.endMin - t <= HORIZON_MIN) Example(x, QUICK_BAD_TARGET, MINUTE_WEIGHT) else Example(x, 0.0, MINUTE_WEIGHT)
                }
                good && r.warnedMin == null -> out += Example(x, 0.0, MINUTE_WEIGHT)
                else -> {
                    // 끝나기(또는 알림) 10분 안쪽은 '그 뒤 10분'을 다 못 봤다(중도절단). 버리면 높은 노출 구간에서 양성만 남아
                    // 예보가 부풀므로, 본 만큼만 '괜찮았음'으로 센다(무게 = 본 분 / 10).
                    val seen = ((obsEnd - t) / HORIZON_MIN).coerceAtMost(1.0)
                    if (seen > 0) out += Example(x, 0.0, MINUTE_WEIGHT * seen)
                }
            }
        }
        return out
    }

    const val QUICK_BAD_TARGET = 0.6

    /** 예측이 실제와 얼마나 맞았는지(앞 탑승들로만 배운 모델로 다음 탑승을 예측해 모은 값). */
    data class Calibration(
        /** 점검에 쓴 탑승 수 */
        val n: Int,
        /** 평균 예보 확률 / 실제 비율(약한 라벨은 목표값 평균) */
        val meanP: Double,
        val meanY: Double,
        /** 브라이어 점수(낮을수록 좋음)와 '늘 같은 비율로 찍기'의 브라이어 점수 */
        val brier: Double,
        val brierBase: Double,
        /** 5구간 신뢰도 표: (구간 평균 예보, 실제 비율, 개수) */
        val bins: List<Triple<Double, Double, Int>>,
    ) {
        /** 기준 대비 나아진 정도(1 = 완벽, 0 = 기준과 같음, 음수 = 더 나쁨) */
        val skill: Double get() = if (brierBase <= 1e-9) 0.0 else 1 - brier / brierBase
    }

    data class Trained(
        val model: Model,
        val ridesUsed: Int,
        val labeledRides: Int,
        val strongOnsets: Int,
        val calibration: Calibration,
        /** 학습에 쓴 1분 기록들의 특징 평균(설명의 '평소' 기준) */
        val typicalX: DoubleArray,
    ) {
        /** '내 기록으로 배웠다' = 확실한 불편 기록 3번 이상(약한 단서·😀만으로는 말하지 않는다 — 레드팀 ML M3) */
        val learned: Boolean get() = strongOnsets >= MIN_RIDES
    }

    /**
     * 기록 전체로 처음부터 다시 학습(탑승 80번 × 90분이면 폰에서 1초 안팎일 수 있어 **백그라운드에서** 부른다 — Ai.kt). 시간 순서대로 한 탑승씩 넣으며,
     * 넣기 전에 그 탑승을 예측해 보정 통계를 쌓는다(앞선 기록만 보고 맞혔는지 = 정직한 검증).
     */
    fun train(rides: List<RideRecord>, reliability: (Signal) -> Double): Trained {
        var model = Model()
        val seen = mutableListOf<Example>()
        val ps = mutableListOf<Double>(); val ys = mutableListOf<Double>(); val ws = mutableListOf<Double>()
        var labeled = 0; var used = 0; var strong = 0; var calRides = 0
        val sum = DoubleArray(NAMES.size); var cnt = 0
        var baseSum = 0.0; var baseN = 0.0
        var brierBase = 0.0
        for (r in rides.sortedBy { it.startMs }) {
            val ex = examples(r, reliability)
            if (ex.isEmpty()) continue
            used++
            if (r.onsetMin != null || r.quick != null || r.signals.isNotEmpty()) labeled++
            if (r.onsetMin != null) strong++
            // 보정 점검은 목표가 0 또는 1 인 예시만(약한 라벨·이모지 '불편'의 중간 목표값은 '실제'가 아니라서),
            // 앞선 기록만으로 배운 모델로. 불편 기록이 없는 탑승도 넣는다(빼면 '실제'가 부풀어 보인다).
            val sureEx = ex.filter { it.y == 0.0 || it.y == 1.0 }
            if (sureEx.isNotEmpty()) {
                calRides++
                val base = if (baseN > 0) baseSum / baseN else sigmoid(PRIOR_MEAN[0])
                for (e in sureEx) {
                    val p = model.predict(e.x)
                    ps += p; ys += e.y; ws += e.w
                    brierBase += e.w * (base - e.y) * (base - e.y)
                }
                sureEx.forEach { baseSum += it.w * it.y; baseN += it.w }
            }
            ex.forEach { e -> e.x.indices.forEach { sum[it] += e.x[it] }; cnt++ }
            seen += ex
            model = Model.fit(seen, model.m)
        }
        val n = ps.size
        val wSum = ws.sum()
        fun wavg(idx: List<Int>, v: List<Double>): Double { val w = idx.sumOf { ws[it] }; return if (w <= 0) 0.0 else idx.sumOf { ws[it] * v[it] } / w }
        val brier = if (wSum <= 0) 0.0 else ps.indices.sumOf { ws[it] * (ps[it] - ys[it]).let { d -> d * d } } / wSum
        val bins = (0 until 5).map { b ->
            val idx = ps.indices.filter { val p = ps[it]; p >= b * 0.2 && (p < (b + 1) * 0.2 || b == 4) }
            Triple(wavg(idx, ps), wavg(idx, ys), idx.size)
        }
        val all = ps.indices.toList()
        return Trained(
            model, used, labeled, strong,
            Calibration(calRides, wavg(all, ps), wavg(all, ys), brier, if (wSum <= 0) 0.0 else brierBase / wSum, bins),
            if (cnt == 0) DoubleArray(NAMES.size) else DoubleArray(NAMES.size) { sum[it] / cnt },
        )
    }

    enum class Level(private val ko: String, private val en: String) {
        CLEAR("맑음", "Clear"), CAUTION("주의", "Caution"), SOON("곧 불편", "Sick soon");
        val label: String get() = T.r(ko, en)
    }

    data class Now(
        val p: Double,
        val level: Level,
        /** 이대로면 '곧 불편'(50%)이 될 때까지 남은 분(1시간 안에 안 오면 null, 이미면 0) */
        val minutesToSoon: Int?,
        val reason: String?,
        val learning: Boolean,
    )

    fun level(p: Double) = when { p >= SOON_P -> Level.SOON; p >= CAUTION_P -> Level.CAUTION; else -> Level.CLEAR }

    /** 지금 예보. 남은 시간은 최근 5분 흔들림이 그대로 이어진다고 보고 1분씩 앞으로 굴려 본다. */
    fun now(t: Trained, m: Minute, startHour: Int): Now {
        val x = features(m, startHour)
        val p = t.model.predict(x)
        var eta: Int? = if (p >= SOON_P) 0 else null
        if (eta == null) {
            val ratePerMin = m.dose5 * m.dose5 / 5.0
            for (k in 1..60) {
                val f = m.copy(minute = m.minute + k, dose = sqrt(m.dose * m.dose + ratePerMin * k))
                if (t.model.predict(features(f, startHour)) >= SOON_P) { eta = k; break }
            }
        }
        return Now(p, level(p), eta, explain(t, x), !t.learned)
    }

    private val REASONS get() = mapOf(
        "dose" to T.r("흔들림이 꽤 쌓여서", "Motion has built up"),
        "dose5" to T.r("흔들림이 평소보다 빨리 쌓여서", "Motion is building up faster than usual"),
        "lowfreq" to T.r("느린 출렁임이 많아서", "Lots of slow swaying"),
        "minutes" to T.r("오래 타고 있어서", "Long time riding"),
        "screen" to T.r("화면을 오래 보고 있어서", "Long screen time"),
        "night" to T.r("늦은 시간이라", "It's late"),
        "railboat" to T.r("기차나 배의 흔들림이라", "Train or boat motion"),
    )

    /** 평소(학습한 기록의 평균)보다 확률을 가장 많이 올린 이유 하나. 뚜렷한 게 없으면 null. */
    fun explain(t: Trained, x: DoubleArray): String? {
        val base = if (t.typicalX.all { it == 0.0 }) features(Minute(10, DOSE_REF * 0.4, DOSE5_REF * 0.4, 0.2, 0.5), 12) else t.typicalX
        var best = -1; var bestC = 0.25
        for (i in 1 until x.size) {
            val c = t.model.m[i] * (x[i] - base[i])
            if (c > bestC) { best = i; bestC = c }
        }
        return if (best < 0) null else REASONS[NAMES[best]]
    }

    fun pct(p: Double) = String.format(Locale.US, "%.0f%%", p * 100)

    /** 로그 손실(테스트용) */
    fun logLoss(p: Double, y: Double) = -(y * ln(p.coerceIn(1e-9, 1.0)) + (1 - y) * ln((1 - p).coerceIn(1e-9, 1.0)))
}
