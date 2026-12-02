package io.github.manaofacsha.ridedots.context

import io.github.manaofacsha.ridedots.i18n.T
import kotlin.math.sqrt

/**
 * 지금 어디서 폰을 쓰는지 자동으로 알아낸다(v0.6.0). 위치 권한·인터넷·구글 서비스 없이 폰 센서만 쓴다.
 *
 * - 걷기: 위아래 가속이 크고(표준편차 ≥ WALK_STD) 걸음 리듬(1.2~2.8 Hz)이 뚜렷하다.
 * - 차량(도로): 엔진·노면 때문에 잔진동이 계속 있고(VIB_MIN 이상), 출발·정지·커브의 느린 수평 가속이 있다.
 * - 철도(기차·전철): 차량 조건 + 전기 열차의 자기장 세기 출렁임(MAG_RAIL 이상). 자기장 '세기'는 폰을 돌려도 거의 안 바뀐다.
 * - 배: 진동은 작은데 폰이 몇 초 주기로 천천히 계속 기운다(롤링).
 * - 멈춤(차 밖일 수 있음): 진동도 수평 가속도 거의 없다. 신호 대기와 구분하려고 오래 이어질 때만 '차 밖'으로 본다.
 *
 * 기준값은 모두 [추정]이다(실차 기록으로 조정 필요 — docs/CONTEXT.md). 그래서
 * ① 10초 창 하나로 정하지 않고 최근 1분 중 다수로 정하며 ② 확실하지 않으면 '모름'으로 두고 아무것도 바꾸지 않는다.
 */
enum class Ctx(private val ko: String, private val en: String, val vehicle: Boolean) {
    UNKNOWN("확인 중", "Checking", false),
    STILL("멈춰 있음", "Stopped", false),
    WALKING("걷는 중", "Walking", false),
    ROAD("차나 버스", "Car or bus", true),
    RAIL("기차나 전철", "Train or subway", true),
    BOAT("배", "Boat", true);

    /** 화면에 보이는 이름(언어에 따라) */
    val label: String get() = T.r(ko, en)
}

/** 10초 창 하나의 특징값(테스트·진단 화면용으로 공개). */
data class WindowFeatures(
    /** 위아래 가속 표준편차(m/s², 손 움직임 구간 제외) */
    val vertStd: Double,
    /** 위아래 가속의 주된 리듬(Hz, 영점 교차로 추정) */
    val vertFreq: Double,
    /** 느린 수평 가속(점 계산값) 실효값(m/s²) */
    val horizRms: Double,
    /** 자기장 세기 표준편차(µT). 자기장 센서가 없으면 -1 */
    val magStd: Double,
    /** 중력 방향(기울기) 표준편차(도) */
    val tiltStdDeg: Double,
    /** 손 움직임으로 버린 샘플 비율 */
    val handFraction: Double,
    val samples: Int,
    /** v0.8.0 자기장 샘플 중 폰이 돌고 있던(자이로 > [ContextRules.ROT_RATE]) 비율. 그 샘플은 magStd 에서 뺐다. */
    val magRotFraction: Double = 0.0,
)

object ContextRules {
    const val WALK_STD = 0.9
    val WALK_FREQ = 1.2..2.8
    /** 차량 잔진동 하한. 손에 들고 가만히 앉아 있을 때보다 크고, 차·버스 노면 진동보다 작게 [추정] */
    const val VIB_MIN = 0.06
    /** 이만큼 느린 수평 가속이 있으면 진동이 작아도(부드러운 차) 탈것으로 본다 [추정] */
    const val HORIZ_MOVE = 0.15
    /** 완전히 멈춤 */
    const val STILL_VIB = 0.04
    const val STILL_HORIZ = 0.05
    /** 전기 열차 자기장 출렁임 하한(µT) [추정] */
    const val MAG_RAIL = 3.0
    /** 배 롤링 기울기 표준편차 하한(도) [추정]과 진동 상한 */
    const val BOAT_TILT = 1.5
    const val BOAT_VIB_MAX = 0.12
    /**
     * v0.8.0 승용차를 기차로 오인(회장 제보 2026-12-01) 대책: 폰 자기장 센서는 보정 오차(경철 오프셋)가 있어
     * 폰이 돌면(차가 회전하면) 세기도 출렁인다. 그래서 회전 중 자기장 샘플은 빼고, 남은 샘플이 대부분일 때만 철도로 본다 [추정].
     */
    const val ROT_RATE = 0.15
    const val MAG_ROT_MAX = 0.5

    fun classify(f: WindowFeatures): Ctx {
        if (f.samples < 50) return Ctx.UNKNOWN
        // 손으로 폰을 계속 움직이면(창의 60% 넘게) 이 창은 판단하지 않는다.
        if (f.handFraction > 0.6) return Ctx.UNKNOWN
        if (f.vertStd >= WALK_STD && f.vertFreq in WALK_FREQ) return Ctx.WALKING
        if (f.vertStd < STILL_VIB && f.horizRms < STILL_HORIZ) return Ctx.STILL
        val moving = f.vertStd >= VIB_MIN || f.horizRms >= HORIZ_MOVE
        if (!moving) {
            // 진동은 작은데 천천히 계속 기운다 → 배일 수 있다(아니면 손에 든 채 가만히: 모름).
            return if (f.tiltStdDeg >= BOAT_TILT && f.vertStd < BOAT_VIB_MAX && f.handFraction < 0.2) Ctx.BOAT else Ctx.UNKNOWN
        }
        if (f.vertStd >= WALK_STD) return Ctx.UNKNOWN // 크게 흔들리지만 걸음 리듬은 아님(뛰기·자전거 등)
        if (f.magStd >= MAG_RAIL && f.magRotFraction <= MAG_ROT_MAX) return Ctx.RAIL
        if (f.tiltStdDeg >= BOAT_TILT && f.vertStd < BOAT_VIB_MAX && f.handFraction < 0.2) return Ctx.BOAT
        return Ctx.ROAD
    }
}

/**
 * 센서 샘플을 10초 창으로 모아 특징을 만들고, 최근 6개 창(1분)으로 안정된 상황을 정한다.
 * 안드로이드 의존 없음(JVM 테스트 대상).
 */
class ContextDetector(private val windowNs: Long = 10_000_000_000L) {
    // 창 누적값
    private var n = 0
    private var hand = 0
    private var vSum = 0.0; private var vSq = 0.0
    private var hSq = 0.0
    private var crossings = 0
    private var lastSign = 0
    private var vMean = 0.0
    private var lastNs = Long.MIN_VALUE
    private var winStartNs = Long.MIN_VALUE
    private var magN = 0; private var magSum = 0.0; private var magSq = 0.0; private var magRot = 0
    // 기울기 흔들림: 중력 단위벡터 각 성분의 분산 합 ≈ 평균 방향 둘레 각도 분산(라디안², 작은 각)
    private var tiltN = 0
    private val uSum = DoubleArray(3); private val uSq = DoubleArray(3)

    private val history = ArrayDeque<Ctx>()
    /** 차량 아닌 창이 연속으로 이어진 시간(초) — '내린 것 같음' 판단 */
    var offVehicleSec = 0.0
        private set
    /** 이번 탑승에서 차량으로 판단된 누적 시간(초) */
    var vehicleSec = 0.0
        private set
    var lastFeatures: WindowFeatures? = null
        private set
    var lastWindow: Ctx = Ctx.UNKNOWN
        private set
    var stable: Ctx = Ctx.UNKNOWN
        private set
    /** 상황별 누적 초(연구 기록용) */
    val secondsBy = mutableMapOf<Ctx, Double>()
    /** v0.8.0 사용자 정정으로 배운 개인 보정(없으면 규칙만) */
    var personal: PersonalContext? = null
    /** 이번 탑승에서 사용자가 '지금 ○○예요'로 정한 탈것 */
    var userLock: Ctx? = null
        private set
    /** 최근 창 특징(정정할 때 '이 창들이 그 탈것'이라고 기록하는 데 쓴다) */
    val recent = ArrayDeque<WindowFeatures>()

    /** 사용자 정정: 지금 탈것을 [c] 로 고정하고, 최근 창들을 그 탈것의 예로 돌려준다(저장은 부르는 쪽). */
    fun correct(c: Ctx): List<WindowFeatures> {
        require(c.vehicle)
        userLock = c
        history.clear(); history.addLast(c); history.addLast(c); history.addLast(c)
        stable = c
        return recent.toList()
    }

    fun reset() {
        clearWindow(); winStartNs = Long.MIN_VALUE; lastNs = Long.MIN_VALUE; vMean = 0.0
        history.clear(); offVehicleSec = 0.0; vehicleSec = 0.0; lastFeatures = null
        lastWindow = Ctx.UNKNOWN; stable = Ctx.UNKNOWN; secondsBy.clear(); userLock = null; recent.clear()
    }

    private fun clearWindow() {
        n = 0; hand = 0; vSum = 0.0; vSq = 0.0; hSq = 0.0; crossings = 0; lastSign = 0
        magN = 0; magSum = 0.0; magSq = 0.0; magRot = 0; tiltN = 0; uSum.fill(0.0); uSq.fill(0.0)
    }

    /**
     * 가속 샘플 하나. [vertical] = 선형 가속의 위아래 성분(m/s²), [horiz] = 점 계산용 느린 수평 가속 크기,
     * [up] = 중력 방향 단위벡터(기기 좌표), [handHold] = 손 움직임으로 믿을 수 없는 샘플.
     * 창이 끝나면 그 창의 판단을 돌려준다(아니면 null).
     */
    fun onAccel(vertical: Float, horiz: Float, upX: Float, upY: Float, upZ: Float, handHold: Boolean, tNs: Long): Ctx? {
        if (winStartNs == Long.MIN_VALUE) winStartNs = tNs
        val dt = if (lastNs == Long.MIN_VALUE) 0.0 else ((tNs - lastNs) / 1e9).coerceIn(0.0, 0.5)
        lastNs = tNs
        n++
        if (handHold) {
            hand++
        } else {
            val v = vertical.toDouble()
            vSum += v; vSq += v * v
            hSq += horiz.toDouble() * horiz
            // 걸음 리듬: 느린 평균(τ≈1초)을 뺀 위아래 가속의 영점 교차(±0.3 m/s² 히스테리시스)
            if (dt > 0) vMean += (v - vMean) * (dt / (1.0 + dt))
            val d = v - vMean
            val s = if (d > 0.3) 1 else if (d < -0.3) -1 else 0
            if (s != 0) { if (lastSign != 0 && s != lastSign) crossings++; lastSign = s }
            tiltN++
            val u = doubleArrayOf(upX.toDouble(), upY.toDouble(), upZ.toDouble())
            for (k in 0..2) { uSum[k] += u[k]; uSq[k] += u[k] * u[k] }
        }
        if (tNs - winStartNs >= windowNs) {
            val c = closeWindow((tNs - winStartNs) / 1e9)
            winStartNs = tNs
            return c
        }
        return null
    }

    /** [rotating] = 폰이 돌고 있는 중(자이로 크기 > ROT_RATE). 그 샘플은 세기 출렁임 계산에서 뺀다. */
    fun onMag(magnitudeUt: Float, rotating: Boolean = false) {
        if (rotating) { magRot++; return }
        magN++; magSum += magnitudeUt; magSq += magnitudeUt.toDouble() * magnitudeUt
    }

    private fun std(sum: Double, sq: Double, k: Int) = if (k < 2) 0.0 else sqrt(((sq - sum * sum / k) / (k - 1)).coerceAtLeast(0.0))

    private fun closeWindow(spanSec: Double): Ctx {
        val good = n - hand
        val f = WindowFeatures(
            vertStd = std(vSum, vSq, good),
            vertFreq = if (spanSec > 0) crossings / 2.0 / spanSec else 0.0,
            horizRms = if (good > 0) sqrt(hSq / good) else 0.0,
            magStd = if (magN >= 5) std(magSum, magSq, magN) else -1.0,
            tiltStdDeg = Math.toDegrees(sqrt((0..2).sumOf { k -> std(uSum[k], uSq[k], tiltN).let { it * it } })),
            handFraction = if (n > 0) hand.toDouble() / n else 0.0,
            samples = n,
            magRotFraction = if (magN + magRot > 0) magRot.toDouble() / (magN + magRot) else 0.0,
        )
        clearWindow()
        var c = ContextRules.classify(f)
        // v0.8.0 기기 안 개인 보정: 사용자가 '지금 ○○예요'로 고친 기록과 가까우면 그 탈것으로(탈것끼리만 바꾼다).
        if (c.vehicle) personal?.classify(f)?.let { c = it }
        // 이번 탑승에서 사용자가 직접 정한 탈것은 걷기·멈춤이 아니면 그대로 쓴다.
        userLock?.let { if (c.vehicle || c == Ctx.UNKNOWN) c = it }
        recent.addLast(f); while (recent.size > HISTORY) recent.removeFirst()
        lastFeatures = f; lastWindow = c
        push(c, spanSec)
        return c
    }

    private fun push(c: Ctx, spanSec: Double) {
        history.addLast(c)
        while (history.size > HISTORY) history.removeFirst()
        val prev = stable
        stable = decide(history.toList(), prev)
        secondsBy[stable] = (secondsBy[stable] ?: 0.0) + spanSec
        if (stable.vehicle) { vehicleSec += spanSec; offVehicleSec = 0.0 }
        else if (stable == Ctx.WALKING || stable == Ctx.STILL) offVehicleSec += spanSec
    }

    companion object {
        const val HISTORY = 6

        /**
         * 최근 창들로 안정된 상황을 정한다.
         * - 걷기가 6개 중 3개 이상 → 걷기(내림).
         * - 탈것 창이 3개 이상 → 그중 가장 많은 탈것(같으면 이전 값 유지).
         * - 탈것으로 확정된 뒤에는 멈춤 창이 섞여도(신호 대기·역 정차) 6개 모두 탈것이 아닐 때까지 유지.
         * - 멈춤이 6개 모두 → 멈춤.
         */
        fun decide(h: List<Ctx>, prev: Ctx): Ctx {
            if (h.isEmpty()) return Ctx.UNKNOWN
            if (h.count { it == Ctx.WALKING } >= 3) return Ctx.WALKING
            val veh = h.filter { it.vehicle }
            if (veh.size >= 3) {
                val counts = veh.groupingBy { it }.eachCount()
                val top = counts.maxOf { it.value }
                val best = counts.filter { it.value == top }.keys
                return if (prev in best) prev else best.first()
            }
            if (prev.vehicle && veh.isNotEmpty()) return prev
            if (h.size >= HISTORY && h.all { it == Ctx.STILL }) return Ctx.STILL
            if (prev.vehicle && h.none { it.vehicle } && h.size >= HISTORY) return if (h.count { it == Ctx.STILL } >= 3) Ctx.STILL else Ctx.UNKNOWN
            return if (prev == Ctx.WALKING || prev == Ctx.STILL) {
                if (h.takeLast(3).none { it == prev }) Ctx.UNKNOWN else prev
            } else if (prev.vehicle) prev else Ctx.UNKNOWN
        }
    }
}


/**
 * 기기 안 개인 보정(v0.8.0): 사용자가 '지금 차예요/기차예요/배예요'로 고친 10초 창들을 기억해 두고,
 * 새 창이 그 기억과 가까우면(표준화한 특징 공간에서 가장 가까운 3개 중 다수) 그 탈것으로 본다.
 * 탈것끼리만 바꾼다(걷기·멈춤 판단은 규칙 그대로). 기억은 기기 안에만(ridedots_ctx.csv), 최근 [MAX]개.
 */
class PersonalContext(val examples: List<Pair<WindowFeatures, Ctx>>) {
    fun classify(f: WindowFeatures): Ctx? {
        if (examples.size < MIN_EXAMPLES) return null
        val v = vec(f)
        val near = examples.map { (e, c) -> dist(vec(e), v) to c }.sortedBy { it.first }.take(K)
        if (near.first().first > RADIUS) return null
        val top = near.groupingBy { it.second }.eachCount().maxByOrNull { it.value } ?: return null
        return if (top.value >= 2 || near.size == 1) top.key else near.first().second
    }

    companion object {
        const val K = 3
        const val MIN_EXAMPLES = 3
        /** 이보다 멀면(로그 특징 거리) 기억과 다른 상황이라 보고 규칙을 쓴다 [설계 선택] */
        const val RADIUS = 1.2
        const val MAX = 120

        /** 크기가 수십 배 차이 나는 특징이라 로그로 맞춘다. */
        fun vec(f: WindowFeatures) = doubleArrayOf(
            kotlin.math.ln(f.vertStd + 0.02), kotlin.math.ln(f.horizRms + 0.02),
            kotlin.math.ln(f.magStd.coerceAtLeast(0.0) + 0.3), kotlin.math.ln(f.tiltStdDeg + 0.3),
        )

        fun dist(a: DoubleArray, b: DoubleArray) = sqrt(a.indices.sumOf { (a[it] - b[it]) * (a[it] - b[it]) })

        fun line(f: WindowFeatures, c: Ctx) = String.format(java.util.Locale.US, "%s,%.4f,%.3f,%.4f,%.3f,%.3f,%.3f",
            c.name, f.vertStd, f.vertFreq, f.horizRms, f.magStd, f.tiltStdDeg, f.magRotFraction)

        fun parse(lines: List<String>): List<Pair<WindowFeatures, Ctx>> = lines.mapNotNull { l ->
            val c = l.split(',')
            runCatching {
                WindowFeatures(c[1].toDouble(), c[2].toDouble(), c[3].toDouble(), c[4].toDouble(), c[5].toDouble(), 0.0, 500, c[6].toDouble()) to
                    Ctx.valueOf(c[0]).also { require(it.vehicle) }
            }.getOrNull()
        }
    }
}

/** 개인 보정 기억 파일 */
class PersonalContextStore(val file: java.io.File) {
    fun load(): PersonalContext = synchronized(LOCK) {
        PersonalContext(if (file.exists()) PersonalContext.parse(runCatching { file.readLines() }.getOrDefault(emptyList())) else emptyList())
    }

    fun add(features: List<WindowFeatures>, c: Ctx) = synchronized(LOCK) {
        val old = load().examples
        val all = (old + features.filter { it.samples >= 50 && it.handFraction <= 0.6 }.map { it to c }).takeLast(PersonalContext.MAX)
        runCatching { file.writeText(all.joinToString("\n") { PersonalContext.line(it.first, it.second) } + "\n") }
    }

    fun clear() = synchronized(LOCK) { file.delete() }

    companion object {
        const val FILE_NAME = "ridedots_ctx.csv"
        private val LOCK = Any()
    }
}
