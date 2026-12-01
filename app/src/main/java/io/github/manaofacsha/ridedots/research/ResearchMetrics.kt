package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.dose.Biquad
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.sqrt

/**
 * 연구 참여용 흔들림 요약 숫자(v0.7.0, docs/DATA_PLAN.md 3.2). 원시 센서값은 저장하지 않고 탑승이 끝날 때 숫자 몇 개만 남긴다.
 *
 * - msdv_lat / msdv_lon: 0.1~0.5 Hz 대역(승용차 멀미를 가장 잘 일으키는 느린 흔들림, Griffin & Newman 2004)만 남긴
 *   좌우·앞뒤 가속의 MSDV = √∫a²dt (m/s^1.5). 2차 버터워스 고역(0.1 Hz) × 저역(0.5 Hz).
 * - lowfreq_energy: 0.1 Hz 아래(긴 커브·가감속) 수평 가속의 평균 제곱(m²/s⁴). 2차 버터워스 저역 0.1 Hz.
 *   주의: 선형 가속 센서의 작은 영점 치우침도 여기에 섞인다 → 탑승끼리 비교용 상대값으로만 쓴다.
 * - phone_pitch_med: 중력 방향으로 구한 폰 화면 기울기(0° = 바닥에 눕힘, 90° = 세움)의 중앙값. 화면 높이 대용(Kuiper 등 2018).
 *
 * 입력은 멀미 게이지(MotionDose)와 같은 '차 기준 좌우·앞뒤 가속'이고, 손으로 폰을 움직이는 구간은 [skip] 으로 뺀다.
 * 불규칙한 센서 샘플은 0.1초 평균(10 Hz)으로 고른 뒤 필터를 돌린다.
 */
class ResearchMetrics {
    private val fs = 10.0
    private val bandX = band(); private val bandY = band()
    private val lowX = low(); private val lowY = low()

    private var sumX = 0.0; private var sumY = 0.0; private var n = 0
    private var binStart = Long.MIN_VALUE; private var last = Long.MIN_VALUE

    private var energyLat = 0.0; private var energyLon = 0.0
    private var lowSq = 0.0
    var measuredSec = 0.0
        private set

    private val pitchHist = IntArray(181)
    private var lastPitchNs = Long.MIN_VALUE

    fun reset() {
        (bandX + bandY + lowX + lowY).forEach { it.reset() }
        sumX = 0.0; sumY = 0.0; n = 0; binStart = Long.MIN_VALUE; last = Long.MIN_VALUE
        energyLat = 0.0; energyLon = 0.0; lowSq = 0.0; measuredSec = 0.0
        pitchHist.fill(0); lastPitchNs = Long.MIN_VALUE
    }

    fun add(lateral: Float, longitudinal: Float, tsNs: Long) {
        if (last != Long.MIN_VALUE && tsNs - last > GAP_NS) { flush(partial = true); binStart = Long.MIN_VALUE }
        last = tsNs
        if (binStart == Long.MIN_VALUE) binStart = tsNs
        sumX += lateral; sumY += longitudinal; n++
        if (tsNs - binStart >= BIN_NS) { flush(partial = false); binStart = tsNs }
    }

    fun skip(tsNs: Long) {
        if (last != Long.MIN_VALUE && tsNs - last > GAP_NS) { flush(partial = true); binStart = Long.MIN_VALUE }
    }

    /** 중력 벡터(폰 좌표, m/s²). 0.5초에 한 번만 센다(샘플 빈도 차이로 치우치지 않게). */
    fun addGravity(gx: Float, gy: Float, gz: Float, tsNs: Long) {
        if (lastPitchNs != Long.MIN_VALUE && tsNs - lastPitchNs < 500_000_000L) return
        val g = sqrt((gx * gx + gy * gy + gz * gz).toDouble())
        if (g < 5.0) return
        lastPitchNs = tsNs
        val deg = Math.toDegrees(acos((gz / g).coerceIn(-1.0, 1.0))).toInt().coerceIn(0, 180)
        pitchHist[deg]++
    }

    private fun flush(partial: Boolean) {
        if (n == 0) return
        val x = sumX / n; val y = sumY / n
        sumX = 0.0; sumY = 0.0; n = 0
        if (partial) return
        var bx = x; var by = y
        for (f in bandX) bx = f.step(bx)
        for (f in bandY) by = f.step(by)
        var lx = x; var ly = y
        for (f in lowX) lx = f.step(lx)
        for (f in lowY) ly = f.step(ly)
        val dt = 1.0 / fs
        energyLat += bx * bx * dt
        energyLon += by * by * dt
        lowSq += (lx * lx + ly * ly) * dt
        measuredSec += dt
    }

    /** v0.8.0 예보 특징: 느린(0.1 Hz 아래) 흔들림이 차지하는 비율 0..1 (지금까지 누적) */
    val lowFreqShare: Double get() = (lowSq + energyLat + energyLon).let { if (it <= 1e-12) 0.0 else lowSq / it }

    /** 30초 넘게 재야 값을 준다(짧으면 필터가 자리 잡기 전이라 의미 없음). */
    val msdvLat: Double? get() = if (measuredSec >= 30) sqrt(energyLat) else null
    val msdvLon: Double? get() = if (measuredSec >= 30) sqrt(energyLon) else null
    val lowFreqEnergy: Double? get() = if (measuredSec >= 30) lowSq / measuredSec else null
    val pitchMedian: Int?
        get() {
            val total = pitchHist.sum()
            if (total < 10) return null
            var acc = 0
            for (d in 0..180) { acc += pitchHist[d]; if (acc * 2 >= total) return d }
            return null
        }

    companion object {
        private const val BIN_NS = 100_000_000L
        private const val GAP_NS = 1_000_000_000L
        private val Q = 1 / sqrt(2.0)
        const val F_LO = 0.1
        const val F_HI = 0.5

        fun band(fs: Double = 10.0): List<Biquad> {
            val wl = 2 * PI * F_LO; val wh = 2 * PI * F_HI
            return listOf(
                Biquad.bilinear(1.0, 0.0, 0.0, 1.0, wl / Q, wl * wl, fs, F_LO),
                Biquad.bilinear(0.0, 0.0, wh * wh, 1.0, wh / Q, wh * wh, fs, F_HI),
            )
        }

        fun low(fs: Double = 10.0): List<Biquad> {
            val wl = 2 * PI * F_LO
            return listOf(Biquad.bilinear(0.0, 0.0, wl * wl, 1.0, wl / Q, wl * wl, fs, F_LO))
        }
    }
}
