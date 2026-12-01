package io.github.manaofacsha.ridedots.dose

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 멀미 게이지(v0.5.0): 이번 탑승에서 '멀미를 일으키는 흔들림'이 얼마나 쌓였는지 잰다.
 *
 * 계산 틀은 ISO 2631-1:1997 의 멀미 노출량(MSDV = √∫ a_w(t)² dt, 단위 m/s^1.5, Lawther & Griffin 1987)이다.
 * a_w 는 '사람이 멀미하기 쉬운 느린 흔들림'만 남기는 주파수 가중을 거친 가속이다.
 * - 표준(Wf)은 수직축(배의 위아래) 전용이다. 승용차는 0.1~0.5 Hz 좌우·앞뒤 흔들림이 가장 크고(Griffin & Newman 2004),
 *   좌우 노출이 늘수록 메스꺼움이 늘었다(Turner & Griffin 1999). 그래서 **수평 두 축**에 좌우 진동 실험에서 나온 가중(Wh)을 쓴다.
 * - 표준의 '노출량 × 1/3 = 토하는 사람 %' 는 수직축 집단 보정값이라 쓰지 않는다. 대신 **같은 사람의 탑승끼리 비교하는
 *   상대 눈금**으로만 쓰고, 기준은 사람마다 배운다(OnsetModel). 개인 기준이 집단 기준보다 다음 탑승 예측 오차가 절반이었다(Irmak 등 2021).
 * - 입력은 CuePipeline 이 쓰는 '차 기준 수평 가속'(영점 보정·저역 필터 뒤)이다. 손으로 폰을 움직이는 동안은 값을 믿을 수 없어 넣지 않는다.
 * - 화면이 꺼진 동안은 센서를 멈추므로 재지 않는다(그동안은 화면을 안 보니 멀미에도 덜 불리하다).
 *
 * 센서 샘플은 불규칙(약 50 Hz)하므로 0.1초 구간 평균으로 10 Hz 로 고른 뒤 필터를 돌린다.
 */
class MotionDose {
    private val fs = FS
    private val filtersX = Wh.chain(fs)
    private val filtersY = Wh.chain(fs)

    private var binSumX = 0.0
    private var binSumY = 0.0
    private var binN = 0
    private var binStartNs = Long.MIN_VALUE
    private var lastNs = Long.MIN_VALUE

    /** ∫ a_w² dt (m²/s³) */
    var energy = 0.0
        private set

    /** 실제로 잰 시간(초). 손 움직임·화면 꺼짐 구간은 빠진다. */
    var measuredSec = 0.0
        private set

    /** 멀미 노출량 MSDV(m/s^1.5) */
    val dose: Double get() = sqrt(energy)

    private val recent = ArrayDeque<Pair<Double, Double>>() // (measuredSec, energy) 1분 간격 기록

    fun reset() {
        filtersX.forEach { it.reset() }; filtersY.forEach { it.reset() }
        binSumX = 0.0; binSumY = 0.0; binN = 0; binStartNs = Long.MIN_VALUE; lastNs = Long.MIN_VALUE
        energy = 0.0; measuredSec = 0.0; recent.clear()
    }

    /**
     * 샘플 하나(차 기준 좌우·앞뒤 가속, m/s²). [timestampNs] 는 센서 시각.
     * 샘플 사이가 1초 넘게 비면(손 움직임·화면 꺼짐) 그 구간은 재지 않은 것으로 하고 이어서 잰다.
     */
    fun add(lateral: Float, longitudinal: Float, timestampNs: Long) {
        if (lastNs != Long.MIN_VALUE && timestampNs - lastNs > GAP_NS) {
            flushBin(partial = true)
            binStartNs = Long.MIN_VALUE
        }
        lastNs = timestampNs
        if (binStartNs == Long.MIN_VALUE) binStartNs = timestampNs
        binSumX += lateral; binSumY += longitudinal; binN++
        if (timestampNs - binStartNs >= BIN_NS) {
            flushBin(partial = false)
            binStartNs = timestampNs
        }
    }

    /** 손 움직임 등으로 이번 샘플을 버릴 때: 시계만 넘겨 빈 구간을 '재지 않음'으로 처리한다. */
    fun skip(timestampNs: Long) {
        if (lastNs != Long.MIN_VALUE && timestampNs - lastNs > GAP_NS) {
            flushBin(partial = true); binStartNs = Long.MIN_VALUE
        }
    }

    private fun flushBin(partial: Boolean) {
        if (binN == 0) return
        val x = binSumX / binN; val y = binSumY / binN
        binSumX = 0.0; binSumY = 0.0; binN = 0
        if (partial) return // 잘린 구간은 버린다(시간 간격이 맞지 않음)
        var ax = x; var ay = y
        for (f in filtersX) ax = f.step(ax)
        for (f in filtersY) ay = f.step(ay)
        val dt = 1.0 / fs
        energy += (ax * ax + ay * ay) * dt
        measuredSec += dt
        val last = recent.lastOrNull()
        if (last == null || measuredSec - last.first >= 60.0) {
            recent.addLast(measuredSec to energy)
            while (recent.size > RATE_WINDOW_MIN + 1) recent.removeFirst()
        }
    }

    /** 최근 몇 분 동안 energy 가 쌓인 속도(m²/s³ 를 초당). 잰 시간이 2분 미만이면 null. */
    fun energyRatePerSec(): Double? {
        val first = recent.firstOrNull() ?: return null
        val span = measuredSec - first.first
        if (span < 120.0) return null
        return (energy - first.second) / span
    }

    /**
     * 지금 속도로 흔들리면 [targetDose] 에 닿기까지 남은 시간(초). 이미 넘었으면 0, 알 수 없으면 null.
     * 흔들림이 거의 없을 때(신호 대기·고속도로 직진)는 '곧'이 아니라 null 을 준다.
     */
    fun secondsTo(targetDose: Double): Double? {
        val target = targetDose * targetDose
        if (energy >= target) return 0.0
        val rate = energyRatePerSec() ?: return null
        if (rate <= 1e-6) return null
        return (target - energy) / rate
    }

    companion object {
        const val FS = 10.0
        private const val BIN_NS = 100_000_000L
        private const val GAP_NS = 1_000_000_000L
        private const val RATE_WINDOW_MIN = 5
    }
}

/** 2차 IIR 한 단(직접형 II 전치). */
class Biquad(val b0: Double, val b1: Double, val b2: Double, val a1: Double, val a2: Double) {
    private var z1 = 0.0
    private var z2 = 0.0
    fun reset() { z1 = 0.0; z2 = 0.0 }
    fun step(x: Double): Double {
        val y = b0 * x + z1
        z1 = b1 * x - a1 * y + z2
        z2 = b2 * x - a2 * y
        return y
    }

    /** 주파수 f(Hz)에서의 크기 응답 */
    fun gain(f: Double, fs: Double): Double {
        val w = 2 * PI * f / fs
        val (c1, s1) = cos(w) to -sin(w)
        val (c2, s2) = cos(2 * w) to -sin(2 * w)
        val nr = b0 + b1 * c1 + b2 * c2; val ni = b1 * s1 + b2 * s2
        val dr = 1 + a1 * c1 + a2 * c2; val di = a1 * s1 + a2 * s2
        return hypot(nr, ni) / hypot(dr, di)
    }

    companion object {
        /**
         * 아날로그 2차식 (n2 s² + n1 s + n0)/(d2 s² + d1 s + d0) 를 쌍선형 변환으로 디지털화.
         * [prewarpHz] 에서 주파수가 정확히 맞게 미리 비튼다.
         */
        fun bilinear(n2: Double, n1: Double, n0: Double, d2: Double, d1: Double, d0: Double, fs: Double, prewarpHz: Double): Biquad {
            val w = 2 * PI * prewarpHz
            val k = w / kotlin.math.tan(w / (2 * fs))
            val k2 = k * k
            val a0 = d2 * k2 + d1 * k + d0
            return Biquad(
                (n2 * k2 + n1 * k + n0) / a0,
                (2 * n0 - 2 * n2 * k2) / a0,
                (n2 * k2 - n1 * k + n0) / a0,
                (2 * d0 - 2 * d2 * k2) / a0,
                (d2 * k2 - d1 * k + d0) / a0,
            )
        }
    }
}

/**
 * 수평(좌우·앞뒤) 멀미 가중 Wh — Donohew & Griffin 2004(ASEM, 좌우 진동 120명, 30분)가 제안한 모양:
 * 0.0315~0.25 Hz 에서는 가속 그대로(평탄), 0.25 Hz 위로는 옥타브당 12 dB 감소(변위에 비례).
 * 여기서는 0.0315 Hz 2차 고역 × 0.25 Hz 2차 저역(버터워스)으로 근사한다 [추정 — 꺾이는 지점이 둥글다].
 * 앞뒤 축도 같은 가중을 쓴다(Irmak 등 2021 의 앞뒤 0.15~0.5 Hz 실험이 같은 대역에서 멀미를 일으켰다) [추정].
 * 참고: ISO 2631-1 의 Wf(수직, 최대 ≈0.16 Hz)는 수직축 전용이라 쓰지 않았다(Bos 등 2022 도 수평 확장은 아직 제안 단계).
 */
object Wh {
    const val F_LOW = 0.0315
    const val F_HIGH = 0.25
    private val Q = 1 / sqrt(2.0)

    fun chain(fs: Double): List<Biquad> {
        val wl = 2 * PI * F_LOW; val wh = 2 * PI * F_HIGH
        val hp = Biquad.bilinear(1.0, 0.0, 0.0, 1.0, wl / Q, wl * wl, fs, F_LOW)
        val lp = Biquad.bilinear(0.0, 0.0, wh * wh, 1.0, wh / Q, wh * wh, fs, F_HIGH)
        return listOf(hp, lp)
    }

    fun gain(stages: List<Biquad>, f: Double, fs: Double): Double = stages.fold(1.0) { acc, b -> acc * b.gain(f, fs) }
}
