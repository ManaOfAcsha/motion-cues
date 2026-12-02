package io.github.manaofacsha.ridedots.effect

import io.github.manaofacsha.ridedots.i18n.T
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.sqrt

/**
 * '나에게 효과가 있나' 개인 효과 보고서(v0.4.0). 연구 기록 CSV 행만으로 계산하는 순수 로직(JVM 테스트 대상).
 *
 * 원칙: 적은 탑승으로 과장하지 않는다. (2차 레드팀 연구통계 반영, 2026-12-01)
 *  - 판정은 **무작위 배정 탑승만**으로 한다(직접 고르면 '심할 것 같은 날 켜기' 같은 치우침이 생긴다). 전체는 참고로만.
 *  - 점 켬/끔이 각각 [MIN_PER_ARM] 회 미만이면 결론을 내지 않는다("아직 이르다, 무작위 배정대로 N회쯤 더").
 *  - 차이의 불확실성은 Welch t 구간. 탑승마다 같은 점수만 나와도 구간이 0 으로 줄지 않게 표준편차에 아래 한계 [SD_FLOOR].
 *  - 사용자가 탑승마다 결과를 보므로(반복해서 보기 → 우연한 '효과 있음'이 늘어남) '도움' 판정은 **99% 구간**으로 한다.
 *    모의 실험: 95% 로 매번 보면 80회까지 거짓 양성 약 9.5%, 99% 면 약 4%.
 *  - '효과 있어 보임'은 추가로: 차이 [MEANINGFUL] 점 이상, 순위로 봐도 켬 쪽이 낮음(P(켬<끔) ≥ 0.65 — MISC 는 순서 척도),
 *    같은 탈것·비슷한 길이끼리 비교도 같은 방향·절반 이상 크기, 앞쪽 절반·뒤쪽 절반 탑승의 방향이 같음(습관화·이월 점검),
 *    켬·끔의 설문 누락이 크게 다르지 않음(심한 날 설문을 건너뛰면 치우친다). 하나라도 어긋나면 '아직 우연일 수 있어요'.
 * 한계: 본인이 점을 보는지 알기 때문에 기대 효과(플라세보)를 없앨 수 없다. 습관화(시간이 지나며 덜 멀미)도 섞인다 —
 * 무작위 블록 배정이 둘을 어느 정도 고르게 나눈다. docs/EFFICACY.md '개인 효과 보고서'.
 */
object EffectReport {
    const val MIN_PER_ARM = 5
    const val SD_FLOOR = 1.0
    /** 이 점수(MISC) 이상 차이가 나야 '체감되는 차이'로 본다 [추정 — MISC 최소 중요 차이 문헌은 못 찾음]. */
    const val MEANINGFUL = 1.0
    /** 프리셋 추천에 필요한 프리셋별 최소 탑승 수 */
    const val MIN_PER_PRESET = 3
    /** 순위 점검: 켬 탑승이 끔 탑승보다 낮을 확률(동점 절반) */
    const val MIN_SUPERIORITY = 0.65
    /** 이 시간(초)보다 늦게 답한 설문은 기억이 흐릴 수 있다고 표시 [추정] */
    const val LATE_SURVEY_S = 6 * 3600L

    data class Ride(
        val cuesOn: Boolean,
        val misc: Int,
        val rideType: String,
        val durationMin: Int,
        val preset: String,
        val randomized: Boolean,
        val horizon: Boolean,
        /** 시작 시각(정렬용 문자열, yyyy-MM-ddTHH:mm:ss+zzzz) */
        val start: String = "",
        val lateSurvey: Boolean = false,
    )

    enum class Verdict { NO_DATA, TOO_EARLY, LITTLE_SICKNESS, LIKELY_HELPS, SMALL_HELP, NO_CLEAR_DIFF, MAYBE_WORSE, UNCERTAIN }

    data class Arm(val n: Int, val mean: Double, val sd: Double)

    data class PresetLine(val preset: String, val n: Int, val mean: Double)

    data class Report(
        val verdict: Verdict,
        val on: Arm,
        val off: Arm,
        /** 켬 평균 - 끔 평균 (음수 = 켰을 때 덜 멀미) */
        val diff: Double,
        val ciLow: Double,
        val ciHigh: Double,
        /** 같은 탈것·비슷한 길이 묶음끼리 비교한 차이(묶음이 없으면 null) */
        val matchedDiff: Double?,
        val matchedGroups: Int,
        val matchedRides: Int,
        /** 결론을 보기 위해 무작위 배정대로 더 타 볼 대략의 탑승 수(합계). 40 이 넘으면 '수십 회' */
        val moreRides: Int,
        /** 판정에 쓴 무작위 배정 탑승 수(켬+끔) */
        val randomizedRides: Int,
        /** 직접 고른 탑승까지 모두 합친 차이(참고) */
        val allDiff: Double,
        /** 직접 고른(무작위가 아닌) 탑승 수 */
        val manualRides: Int,
        val presets: List<PresetLine>,
        /** 추천 프리셋 id(근거 부족하면 null) */
        val recommendedPreset: String?,
        val horizonOn: Arm?,
        val horizonOff: Arm?,
        /** 설문을 안 남긴 탑승 수(결과에 안 들어감) — 켬/끔 별 */
        val unsurveyed: Int,
        val unsurveyedOn: Int = 0,
        val unsurveyedOff: Int = 0,
        /** 순위로 본 켬<끔 확률(동점 절반) */
        val superiority: Double = Double.NaN,
        /** 99% 구간(판정용) */
        val ci99Low: Double = Double.NaN,
        val ci99High: Double = Double.NaN,
        /** '효과 있어 보임'을 막은 점검 이유(없으면 빈 목록) */
        val cautions: List<String> = emptyList(),
        val lateSurveys: Int = 0,
    )

    /** CSV 행 → 분석 가능한 탑승(설문이 있고, 점 켬/끔이 확실하고, 30초 미만이 아닌 것). */
    fun rides(rows: List<Map<String, String>>): List<Ride> = rows.mapNotNull { r ->
        val cond = r["condition"]
        if (cond != "cues_on" && cond != "cues_off") return@mapNotNull null
        if (r["end_reason"] == "short") return@mapNotNull null
        val misc = r["misc_max"]?.trim()?.toIntOrNull()?.takeIf { it in 0..10 } ?: return@mapNotNull null
        Ride(
            cuesOn = cond == "cues_on",
            misc = misc,
            rideType = r["ride_type"].orEmpty().ifBlank { "other" },
            durationMin = ((r["duration_s"]?.toLongOrNull() ?: 0L) / 60).toInt(),
            preset = r["preset"].orEmpty().ifBlank { "custom" },
            randomized = r["assignment"] == "random_block",
            horizon = r["horizon"] == "1",
            start = r["start_local"].orEmpty(),
            lateSurvey = (r["survey_delay_s"]?.toLongOrNull() ?: 0L) > LATE_SURVEY_S,
        )
    }

    fun unsurveyed(rows: List<Map<String, String>>, cond: String? = null): Int = rows.count {
        (it["condition"] == "cues_on" || it["condition"] == "cues_off") && it["end_reason"] != "short" &&
            it["misc_max"].isNullOrBlank() && (cond == null || it["condition"] == cond)
    }

    /** 순위 점검: 켬 점수가 끔 점수보다 낮은 쌍의 비율(동점은 절반). Mann-Whitney 의 확률 표현. */
    fun superiority(on: List<Int>, off: List<Int>): Double {
        if (on.isEmpty() || off.isEmpty()) return Double.NaN
        var s = 0.0
        for (a in on) for (b in off) s += if (a < b) 1.0 else if (a == b) 0.5 else 0.0
        return s / (on.size * off.size)
    }

    private fun matched(rides: List<Ride>): Triple<Double?, Int, Int> {
        var wSum = 0.0; var dSum = 0.0; var groups = 0; var n = 0
        rides.groupBy { it.rideType to durationBucket(it.durationMin) }.values.forEach { g ->
            val a = g.filter { it.cuesOn }; val b = g.filter { !it.cuesOn }
            if (a.isEmpty() || b.isEmpty()) return@forEach
            val w = a.size.toDouble() * b.size / (a.size + b.size)
            dSum += w * (a.map { it.misc }.average() - b.map { it.misc }.average()); wSum += w
            groups++; n += g.size
        }
        return Triple(if (wSum > 0) dSum / wSum else null, groups, n)
    }

    fun arm(xs: List<Int>): Arm {
        if (xs.isEmpty()) return Arm(0, Double.NaN, Double.NaN)
        val m = xs.average()
        val sd = if (xs.size < 2) Double.NaN else sqrt(xs.sumOf { (it - m) * (it - m) } / (xs.size - 1))
        return Arm(xs.size, m, sd)
    }

    /** 길이 묶음: 20분 미만 / 20~60분 / 60분 이상 */
    fun durationBucket(min: Int) = when { min < 20 -> 0; min < 60 -> 1; else -> 2 }

    fun build(rows: List<Map<String, String>>): Report {
        val all = rides(rows)
        val rides = all.filter { it.randomized }
        val onX = rides.filter { it.cuesOn }.map { it.misc }
        val offX = rides.filter { !it.cuesOn }.map { it.misc }
        val on = arm(onX); val off = arm(offX)
        val diff = if (on.n > 0 && off.n > 0) on.mean - off.mean else Double.NaN
        val allOn = all.filter { it.cuesOn }.map { it.misc }; val allOff = all.filter { !it.cuesOn }.map { it.misc }
        val allDiff = if (allOn.isNotEmpty() && allOff.isNotEmpty()) allOn.average() - allOff.average() else Double.NaN
        val (lo, hi) = ci(on, off)
        val (lo99, hi99) = ci(on, off, ::t995)
        val (matchedDiff, groups, matchedN) = matched(rides)
        val sup = superiority(onX, offX)

        // 설문 누락(켬/끔 별). 무작위 배정 탑승만 센다.
        val randRows = rows.filter { it["assignment"] == "random_block" }
        val missOn = unsurveyed(randRows, "cues_on"); val missOff = unsurveyed(randRows, "cues_off")

        // 앞쪽 절반·뒤쪽 절반(시간순) 방향 점검
        val sorted = rides.sortedBy { it.start }
        val half = sorted.size / 2
        fun dOf(l: List<Ride>): Double? {
            val a = l.filter { it.cuesOn }; val b = l.filter { !it.cuesOn }
            return if (a.size >= 2 && b.size >= 2) a.map { it.misc }.average() - b.map { it.misc }.average() else null
        }
        val dFirst = dOf(sorted.take(half)); val dSecond = dOf(sorted.drop(half))

        val enough = on.n >= MIN_PER_ARM && off.n >= MIN_PER_ARM
        val cautions = mutableListOf<String>()
        if (enough) {
            if (matchedDiff != null && diff < 0 && (matchedDiff >= 0 || matchedDiff > diff / 2))
                cautions += T.r("같은 탈것, 비슷한 길이끼리 비교하면 차이가 작거나 반대예요", "Comparing the same vehicle and similar ride lengths, the difference is small or reversed")
            if (!sup.isNaN() && diff < 0 && sup < MIN_SUPERIORITY)
                cautions += T.r("탑승별로 보면 켰을 때가 늘 낮은 건 아니에요", "Ride by ride, dots on is not always lower")
            if (dFirst != null && dSecond != null && (dFirst < 0) != (dSecond < 0))
                cautions += T.r("앞쪽 탑승과 뒤쪽 탑승의 결과 방향이 달라요(적응이나 시기 영향일 수 있어요)", "Earlier and later rides point in different directions (could be adaptation or timing)")
            val rOn = missOn.toDouble() / (on.n + missOn).coerceAtLeast(1); val rOff = missOff.toDouble() / (off.n + missOff).coerceAtLeast(1)
            if (kotlin.math.abs(missOn - missOff) >= 2 && kotlin.math.abs(rOn - rOff) > 0.2)
                cautions += T.r("켬과 끔 중 한쪽에서 설문을 더 많이 건너뛰었어요", "Surveys were skipped more often with dots on or with dots off")
        }

        val verdict = when {
            on.n == 0 && off.n == 0 -> Verdict.NO_DATA
            !enough -> Verdict.TOO_EARLY
            on.mean < 1.0 && off.mean < 1.0 -> Verdict.LITTLE_SICKNESS
            // 해로움 신호는 일부러 덜 엄격하게(95%, 크기 조건 없음) — 안 맞는 사람에게 빨리 알려 주기 위해.
            lo > 0 -> Verdict.MAYBE_WORSE
            hi99 < 0 && cautions.isNotEmpty() -> Verdict.UNCERTAIN
            hi99 < 0 && -diff >= MEANINGFUL && sup >= MIN_SUPERIORITY -> Verdict.LIKELY_HELPS
            hi99 < 0 -> Verdict.SMALL_HELP
            lo > -MEANINGFUL && hi < MEANINGFUL -> Verdict.NO_CLEAR_DIFF
            else -> Verdict.UNCERTAIN
        }

        // 더 타 볼 횟수(합계): 95% 구간 반폭이 1점쯤 되는 팔당 n ≈ 2(1.96·sd)² [근사]. 이 정도로도 결론이 안 날 수 있다.
        val sdEst = listOf(on.sd, off.sd).filter { !it.isNaN() }.let { if (it.isEmpty()) 2.0 else max(SD_FLOOR, it.average()) }
        val needPerArm = max(MIN_PER_ARM, ceil(2 * (1.96 * sdEst / MEANINGFUL) * (1.96 * sdEst / MEANINGFUL)).toInt())
        val more = when (verdict) {
            Verdict.NO_DATA, Verdict.TOO_EARLY -> {
                // 무작위 블록은 반반이라, 모자란 쪽을 채우려면 대략 그 두 배를 타야 한다.
                2 * max(max(0, MIN_PER_ARM - on.n), max(0, MIN_PER_ARM - off.n))
            }
            Verdict.UNCERTAIN -> max(4, 2 * max(0, needPerArm - minOf(on.n, off.n)))
            else -> 0
        }

        // 프리셋별(점 켬, 무작위 탑승). 참고용 추천: 그 프리셋 MIN_PER_PRESET 회 이상, 다음 프리셋보다 MEANINGFUL 이상 낮고,
        // 점 끔 평균보다도 MEANINGFUL 이상 낮을 때만(여러 프리셋 중 하나를 고르는 것이라 우연히 좋아 보일 수 있다).
        val presets = rides.filter { it.cuesOn }.groupBy { it.preset }
            .map { (k, v) -> PresetLine(k, v.size, v.map { it.misc }.average()) }
            .sortedWith(compareBy({ it.mean }, { -it.n }))
        val eligible = presets.filter { it.n >= MIN_PER_PRESET }
        val recommended = if (eligible.size >= 2 && eligible[1].mean - eligible[0].mean >= MEANINGFUL &&
            off.n >= MIN_PER_ARM && off.mean - eligible[0].mean >= MEANINGFUL) eligible[0].preset else null

        val hz = rides.filter { it.cuesOn }
        val hOnL = hz.filter { it.horizon }.map { it.misc }; val hOffL = hz.filter { !it.horizon }.map { it.misc }
        val showH = hOnL.size >= MIN_PER_PRESET && hOffL.size >= MIN_PER_PRESET

        return Report(verdict, on, off, diff, lo, hi, matchedDiff, groups, matchedN, more, on.n + off.n, allDiff,
            all.count { !it.randomized }, presets, recommended,
            if (showH) arm(hOnL) else null, if (showH) arm(hOffL) else null,
            unsurveyed(rows), missOn, missOff, sup, lo99, hi99, cautions, all.count { it.lateSurvey })
    }

    /** Welch t 구간(기본 95%, 표준편차 아래 한계 SD_FLOOR 적용). 한쪽이라도 2회 미만이면 NaN. */
    fun ci(a: Arm, b: Arm, quantile: (Double) -> Double = ::t975): Pair<Double, Double> {
        if (a.n < 2 || b.n < 2) return Pair(Double.NaN, Double.NaN)
        val va = max(a.sd, SD_FLOOR).let { it * it } / a.n
        val vb = max(b.sd, SD_FLOOR).let { it * it } / b.n
        val se = sqrt(va + vb)
        val df = (va + vb) * (va + vb) / (va * va / (a.n - 1) + vb * vb / (b.n - 1))
        val t = quantile(df)
        val d = a.mean - b.mean
        return Pair(d - t * se, d + t * se)
    }

    /** t 분포 97.5% 분위수(양측 95%). 자유도 1~30 은 표, 그 위는 근사. */
    fun t975(df: Double): Double {
        val table = doubleArrayOf(12.706, 4.303, 3.182, 2.776, 2.571, 2.447, 2.365, 2.306, 2.262, 2.228,
            2.201, 2.179, 2.160, 2.145, 2.131, 2.120, 2.110, 2.101, 2.093, 2.086,
            2.080, 2.074, 2.069, 2.064, 2.060, 2.056, 2.052, 2.048, 2.045, 2.042)
        if (df.isNaN() || df < 1) return table[0]
        // 정수 사이 자유도는 작은 쪽(더 보수적인 값)을 쓴다.
        val k = df.toInt()
        if (k <= 30) return table[k - 1]
        return 1.96 + 2.5 / df   // 자유도 30 초과: 실제 값보다 살짝 크게(보수적)
    }

    /** t 분포 99.5% 분위수(양측 99%). */
    fun t995(df: Double): Double {
        val table = doubleArrayOf(63.657, 9.925, 5.841, 4.604, 4.032, 3.707, 3.499, 3.355, 3.250, 3.169,
            3.106, 3.055, 3.012, 2.977, 2.947, 2.921, 2.898, 2.878, 2.861, 2.845,
            2.831, 2.819, 2.807, 2.797, 2.787, 2.779, 2.771, 2.763, 2.756, 2.750)
        if (df.isNaN() || df < 1) return table[0]
        val k = df.toInt()
        if (k <= 30) return table[k - 1]
        return 2.576 + 6.0 / df
    }

    private fun f1(v: Double) = String.format(Locale.US, "%.1f", v)

    /** 결과 탭 맨 위 한 문장. */
    fun headline(r: Report): String {
        val total = r.on.n + r.off.n
        val counts = T.r("지금까지 무작위 ${total}회(켬 ${r.on.n}, 끔 ${r.off.n})", "So far $total random rides (on ${r.on.n}, off ${r.off.n})")
        val d = abs(r.diff)
        val cmp = when {
            d < 0.05 -> T.r("같음", "the same")
            r.diff < 0 -> T.r("${f1(d)}점 낮음", "${f1(d)} points lower")
            else -> T.r("${f1(d)}점 높음", "${f1(d)} points higher")
        }
        val more = if (r.moreRides > 40) T.r("수십 회 더 필요해요(차이가 작거나 점수가 들쭉날쭉해요)", "dozens more rides are needed (the difference is small or scores vary a lot)")
        else T.r("무작위 배정대로 ${r.moreRides}회쯤 더 타 보세요", "ride about ${r.moreRides} more times as randomly assigned")
        val atLeast = if (r.moreRides > 40) T.r("수십", "dozens of") else "${r.moreRides}"
        return when (r.verdict) {
            Verdict.NO_DATA -> T.r("아직 무작위 배정으로 설문까지 남긴 탑승이 없어요.", "No randomly assigned rides with a survey yet.")
            Verdict.TOO_EARLY -> T.r("$counts: 아직 판단하기 일러요. $more.", "$counts. Too early to tell: $more.")
            Verdict.LITTLE_SICKNESS -> T.r("$counts: 켰을 때도 껐을 때도 멀미가 거의 없어 차이를 알기 어려워요.",
                "$counts. Little sickness with dots on or off, so the difference is hard to tell.")
            Verdict.LIKELY_HELPS -> T.r("$counts: 켰을 때 멀미가 평균 $cmp. 효과 있어 보여요(추정, 기대 효과가 섞였을 수 있어요).",
                "$counts. With dots on, sickness was $cmp on average. It seems to help (estimate; expectations may play a part).")
            Verdict.SMALL_HELP -> T.r("$counts: 켰을 때 평균 $cmp. 조금 도움이 될 수 있지만 차이가 작아요(추정).",
                "$counts. With dots on, sickness was $cmp on average. It may help a little, but the difference is small (estimate).")
            Verdict.NO_CLEAR_DIFF -> T.r("$counts: 켬과 끔의 차이가 거의 없어요(켰을 때 $cmp). 나에게는 효과가 작아 보여요(추정).",
                "$counts. Almost no difference between on and off (on: $cmp). The effect for you looks small (estimate).")
            Verdict.MAYBE_WORSE -> T.r("$counts: 켰을 때 오히려 평균 $cmp. 점이 나에게는 안 맞을 수 있어요(추정).",
                "$counts. With dots on, sickness was actually $cmp on average. Dots may not suit you (estimate).")
            Verdict.UNCERTAIN -> T.r("$counts: 켰을 때 평균 $cmp. 하지만 아직 우연일 수 있어요. 적어도 ${atLeast}회 더 타 봐야 해요(그 뒤에도 결론이 안 날 수 있어요).",
                "$counts. With dots on, sickness was $cmp on average, but it could still be chance. At least $atLeast more rides are needed (and it may still be inconclusive).")
        }
    }

    /** 자세히(여러 줄). 프리셋 이름은 호출하는 쪽이 바꿔 준다. */
    fun details(r: Report, presetName: (String) -> String): List<String> {
        val out = mutableListOf<String>()
        if (r.on.n > 0 || r.off.n > 0) {
            fun a(x: Arm) = if (x.n == 0) "-" else T.r("평균 ${f1(x.mean)}점(${x.n}회)", "average ${f1(x.mean)} (${x.n} rides)")
            out += T.r("멀미 점수(0~10, 가장 심했을 때): 켬 ${a(r.on)}, 끔 ${a(r.off)}", "Sickness score (0 to 10, at worst): on ${a(r.on)}, off ${a(r.off)}")
        }
        val judged = r.verdict != Verdict.TOO_EARLY && r.verdict != Verdict.NO_DATA
        if (!r.ciLow.isNaN() && judged) {
            out += T.r("차이의 범위(95%): ${f1(r.ciLow)} ~ ${f1(r.ciHigh)}점. 0을 걸치면 아직 우연일 수 있어요. " +
                "'효과' 판정은 결과를 매번 확인하는 점을 감안해 더 엄격한 99% 범위로 해요.",
                "Range of the difference (95%): ${f1(r.ciLow)} to ${f1(r.ciHigh)} points. If it includes 0, it could still be chance. " +
                "The 'helps' verdict uses a stricter 99% range because results are checked every time.")
        }
        if (judged) r.matchedDiff?.let {
            out += T.r("같은 탈것, 비슷한 길이끼리 비교(${r.matchedGroups}묶음, ${r.matchedRides}회): 켰을 때 ${f1(abs(it))}점 ${if (it < 0) "낮음" else "높음"}",
                "Same vehicle, similar length (${r.matchedGroups} groups, ${r.matchedRides} rides): with dots on, ${f1(abs(it))} points ${if (it < 0) "lower" else "higher"}")
        }
        if (judged && !r.superiority.isNaN()) out += (r.superiority * 100).toInt().let { T.r("탑승끼리 짝지어 보면 켰을 때가 더 낮았던 비율 $it%", "Paired by ride, dots on was lower $it% of the time") }
        r.cautions.forEach { out += T.r("주의: $it", "Note: $it") }
        if (r.presets.size >= 2) {
            out += T.r("점 켬 탑승의 프리셋별 점수(참고): ", "Dots-on rides by preset (reference): ") + r.presets.joinToString(", ") {
                T.r("${presetName(it.preset)} ${f1(it.mean)}점(${it.n}회)", "${presetName(it.preset)} ${f1(it.mean)} (${it.n} rides)")
            }
            out += r.recommendedPreset?.let {
                T.r("참고: '${presetName(it)}'에서 멀미가 가장 덜했어요. 프리셋은 무작위로 정한 게 아니고 탑승 수도 적어 우연일 수 있어요(과적합 주의).",
                    "Note: sickness was lowest with '${presetName(it)}'. Presets were not randomly assigned and rides are few, so this could be chance (beware of overfitting).")
            } ?: T.r("프리셋 추천은 프리셋마다 ${MIN_PER_PRESET}회 이상 타고, 다른 프리셋이나 점 끔보다 1점 넘게 낮을 때만 해요.",
                "A preset is recommended only after $MIN_PER_PRESET or more rides each, and only if it is more than 1 point lower than other presets or dots off.")
        }
        if (r.horizonOn != null && r.horizonOff != null) {
            out += T.r("수평선 켬 ${f1(r.horizonOn.mean)}점(${r.horizonOn.n}회), 끔 ${f1(r.horizonOff.mean)}점(${r.horizonOff.n}회). 참고용이에요",
                "Horizon on ${f1(r.horizonOn.mean)} (${r.horizonOn.n} rides), off ${f1(r.horizonOff.mean)} (${r.horizonOff.n} rides). For reference only")
        }
        if (r.manualRides > 0) out += T.r("직접 고른 탑승 ${r.manualRides}회는 판정에서 뺐어요(치우칠 수 있어서).",
            "${r.manualRides} rides you chose yourself were left out of the verdict (they may be biased).") +
            (if (!r.allDiff.isNaN()) T.r(" 모두 합치면 켰을 때 ${f1(abs(r.allDiff))}점 ${if (r.allDiff < 0) "낮아요" else "높아요"}(참고).",
                " All combined, dots on was ${f1(abs(r.allDiff))} points ${if (r.allDiff < 0) "lower" else "higher"} (reference).") else "")
        if (r.unsurveyed > 0) out += T.r("설문이 없는 탑승 ${r.unsurveyed}회는 계산에서 빠졌어요", "${r.unsurveyed} rides without a survey were left out") +
            (if (r.unsurveyedOn + r.unsurveyedOff > 0) T.r(" (무작위 중 켬 ${r.unsurveyedOn}, 끔 ${r.unsurveyedOff}).", " (random: on ${r.unsurveyedOn}, off ${r.unsurveyedOff}).") else ".")
        if (r.lateSurveys > 0) out += T.r("6시간이 넘어서 답한 설문 ${r.lateSurveys}회는 기억이 흐릴 수 있어요.", "${r.lateSurveys} surveys answered more than 6 hours later may be less accurate.")
        if (r.on.n + r.off.n > 0) out += T.r("점이 보이는지 스스로 알기 때문에 '기대 효과'가 섞일 수 있어요. 의학적 판단이 아니에요.",
            "You know whether dots are on, so expectations may affect results. This is not medical advice.")
        return out
    }

    // ---------------- v0.8.0 설문 없이 보는 보조 지표 [추정] ----------------
    /** 보조 지표 비교에 필요한 조건별 최소 탑승 수 */
    const val MIN_IMPLICIT = 3
    /** 수동 신호 무게가 이 이상이면 '불편 신호가 있었던 탑승'으로 센다 [설계 선택] */
    const val WEAK_CUT = 0.4

    /** 설문이 없어도 쓸 수 있는 '불편 신호'(속 불편해요·이모지 불편·수동 신호) */
    fun discomfortSignal(r: Map<String, String>): Boolean =
        !r["onset_s"].isNullOrBlank() || r["quick_feel"] == "2" || (r["weak_score"]?.toDoubleOrNull() ?: 0.0) >= WEAK_CUT

    data class Implicit(val n: Int, val signalRate: Double, val longestUseMin: Double)

    private fun implicitOf(rows: List<Map<String, String>>): Implicit = Implicit(
        rows.size,
        if (rows.isEmpty()) 0.0 else rows.count { discomfortSignal(it) }.toDouble() / rows.size,
        rows.mapNotNull { it["longest_use_s"]?.toDoubleOrNull()?.div(60.0) }.average().takeIf { !it.isNaN() } ?: 0.0,
    )

    /**
     * 설문 없이 보는 보조 비교(무작위 배정 탑승만, 5분 이상): 점 켬/끔, 그리고 점 켠 탑승 중 균일/깊이 점.
     * 판정은 하지 않는다 — '추정' 표시와 함께 숫자만. 수동 신호는 멀미 감지로 검증되지 않았다(docs/AI.md).
     */
    fun implicitLines(rows: List<Map<String, String>>): List<String> {
        val ok = rows.filter { it["end_reason"] != "short" && (it["duration_s"]?.toLongOrNull() ?: 0) >= 300 }
        val rnd = ok.filter { it["assignment"] == "random_block" }
        val on = implicitOf(rnd.filter { it["condition"] == "cues_on" })
        val off = implicitOf(rnd.filter { it["condition"] == "cues_off" })
        fun pct(v: Double) = String.format(Locale.US, "%.0f%%", v * 100)
        fun min(v: Double) = String.format(Locale.US, T.r("%.0f분", "%.0f min"), v)
        val out = mutableListOf<String>()
        if (on.n + off.n > 0) {
            out += if (on.n < MIN_IMPLICIT || off.n < MIN_IMPLICIT)
                T.r("[추정, 설문 없이] 점 켬 ${on.n}번, 끔 ${off.n}번. 각각 ${MIN_IMPLICIT}번은 돼야 보조 지표를 보여 드려요.",
                    "[Estimate, no survey] Dots on ${on.n}, off ${off.n}. Extra measures appear after $MIN_IMPLICIT rides each.")
            else T.r("[추정, 설문 없이] 불편 신호가 있었던 탑승: 점 켬 ${pct(on.signalRate)}, 끔 ${pct(off.signalRate)}. " +
                "화면을 끊지 않고 본 가장 긴 시간: 켬 ${min(on.longestUseMin)}, 끔 ${min(off.longestUseMin)}.",
                "[Estimate, no survey] Rides with a discomfort signal: dots on ${pct(on.signalRate)}, off ${pct(off.signalRate)}. " +
                "Longest unbroken screen time: on ${min(on.longestUseMin)}, off ${min(off.longestUseMin)}.")
        }
        val shown = ok.filter { it["condition"] == "cues_on" }
        val uni = implicitOf(shown.filter { it["dot_style"] == "uniform" })
        val dep = implicitOf(shown.filter { it["dot_style"] == "depth" })
        if (dep.n > 0) {
            out += if (uni.n < MIN_IMPLICIT || dep.n < MIN_IMPLICIT)
                T.r("[추정] 균일한 점 ${uni.n}번, 깊이 점 ${dep.n}번. 각각 ${MIN_IMPLICIT}번은 돼야 비교해요.",
                    "[Estimate] Even dots ${uni.n}, depth dots ${dep.n}. Compared after $MIN_IMPLICIT rides each.")
            else T.r("[추정] 불편 신호가 있었던 탑승: 균일한 점 ${pct(uni.signalRate)}, 깊이 점 ${pct(dep.signalRate)} (맞는 완화법 찾기가 고른 탑승이 섞여 있어 무작위 비교보다 근거가 약해요).",
                "[Estimate] Rides with a discomfort signal: even dots ${pct(uni.signalRate)}, depth dots ${pct(dep.signalRate)} (includes rides chosen by What helps me, so the evidence is weaker than a random comparison).")
        }
        if (out.isNotEmpty()) out += T.r("불편 신호는 '불편할 때 누르기', 탑승 끝 이모지 '불편', 화면을 끄고 한동안 안 봄 같은 약한 단서예요(멀미 감지로 검증된 것 아님).",
            "Discomfort signals are weak clues such as 'I feel sick' taps, the end-of-ride 'sick' emoji, or turning the screen off for a while (not proven to detect sickness).")
        return out
    }
}
