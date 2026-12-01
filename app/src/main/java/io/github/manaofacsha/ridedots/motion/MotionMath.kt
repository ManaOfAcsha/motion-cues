package io.github.manaofacsha.ridedots.motion

import kotlin.math.PI
import kotlin.math.sqrt

/** 안드로이드 의존성이 없는 순수 계산 코드. JVM 단위 테스트 대상. */
data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun norm() = sqrt(this dot this)
    fun normalized(): Vec3 {
        val n = norm()
        return if (n < 1e-6f) ZERO else this * (1f / n)
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val X = Vec3(1f, 0f, 0f)
        val Y = Vec3(0f, 1f, 0f)
        val Z = Vec3(0f, 0f, 1f)
    }
}

/**
 * 1차 저역 통과 필터(지수 평활). 샘플 간격이 불규칙해도 dt 로 alpha 를 다시 계산한다.
 * alpha = dt / (RC + dt), RC = 1 / (2π fc)
 */
class LowPass(var cutoffHz: Float, private val initial: Vec3? = null) {
    private var state: Vec3? = initial

    fun reset() { state = initial }

    val value: Vec3 get() = state ?: Vec3.ZERO

    fun update(input: Vec3, dtSec: Float): Vec3 {
        val prev = state
        if (prev == null) {
            state = input
            return input
        }
        if (dtSec <= 0f) return prev
        val rc = 1f / (2f * PI.toFloat() * cutoffHz)
        val alpha = dtSec / (rc + dtSec)
        val next = prev + (input - prev) * alpha
        state = next
        return next
    }
}

/** 차량 기준 가속도. lateral: +오른쪽, longitudinal: +앞쪽(화면 위 방향), 단위 m/s². */
data class RideAccel(val lateral: Float, val longitudinal: Float) {
    val magnitude: Float get() = sqrt(lateral * lateral + longitudinal * longitudinal)
}

object Orientation {
    /**
     * 화면 회전(Surface.ROTATION_0..3 = 0..3)에 따른 "화면 오른쪽"과 "화면 위쪽"을 기기 좌표계 벡터로 돌려준다.
     * 기기 좌표계: x = 세로 화면 기준 오른쪽, y = 위쪽, z = 화면에서 사용자 쪽.
     */
    fun screenAxes(rotation: Int): Pair<Vec3, Vec3> = when (rotation and 3) {
        1 -> Pair(Vec3.Y, -Vec3.X)    // 왼쪽으로 눕힘(가로)
        2 -> Pair(-Vec3.X, -Vec3.Y)   // 거꾸로
        3 -> Pair(-Vec3.Y, Vec3.X)    // 오른쪽으로 눕힘(가로)
        else -> Pair(Vec3.X, Vec3.Y)  // 세로
    }

    private fun horizontal(v: Vec3, up: Vec3) = v - up * (v dot up)

    /**
     * 기기 좌표계의 선형 가속도(중력 제거됨)를 사용자가 보는 화면 기준의 수평 가속도로 바꾼다.
     *
     * @param linear  중력이 제거된 가속도(기기 좌표계)
     * @param gravity 중력 센서 값(기기 좌표계). 정지 상태에서 "위쪽"을 가리킨다(약 +9.8).
     * @param rotation 화면 회전 0..3
     * @return 수평면에 투영한 (오른쪽, 앞쪽) 성분. 중력 정보가 없으면 null.
     *
     * 앞쪽 = 위(중력 반대) × 오른쪽. 폰을 세워 들면 앞쪽은 폰 뒷면 방향(-z),
     * 평평하게 놓으면 화면 위쪽(+y)이 되어, 어떤 기울기에서도 "사용자가 바라보는 방향"이 앞이 된다.
     */
    fun toRide(linear: Vec3, gravity: Vec3, rotation: Int): RideAccel? {
        val up = gravity.normalized()
        if (up == Vec3.ZERO) return null
        val (sRight, sUp) = screenAxes(rotation)
        var right = horizontal(sRight, up)
        val forward: Vec3
        if (right.norm() >= 0.3f) {
            right = right.normalized()
            forward = (up cross right).normalized()
        } else {
            // 화면 오른쪽 축이 거의 수직인 특이 자세(세로 고정 폰을 옆으로 세운 경우 등):
            // 이때 화면 법선은 수평에 가까우므로 폰 뒷면(-z)을 앞으로 본다.
            val back = horizontal(-Vec3.Z, up)
            forward = (if (back.norm() >= 0.3f) back else horizontal(sUp, up)).normalized()
            if (forward == Vec3.ZERO) return null
            right = (forward cross up).normalized()
        }
        val h = horizontal(linear, up)
        return RideAccel(lateral = h dot right, longitudinal = h dot forward)
    }
}

/** 점이 움직일 화면 오프셋(정규화, -1..1). x: +오른쪽, y: +아래쪽(화면 좌표). */
data class DotOffset(val x: Float, val y: Float)

/**
 * 센서 샘플 → 점 오프셋 변환기.
 *  1) 수평 가속도 계산(방향 보정)
 *  2) 느린 바이어스 제거(아주 낮은 주파수 성분 빼기 — 센서 영점 오차 대응)
 *  3) 저역 필터(손떨림·노면 진동 제거)
 *  4) 관성처럼 반대 방향으로 이동: 가속하면 점은 뒤(아래)로, 왼쪽으로 돌면 점은 오른쪽으로.
 */
class MotionProcessor(
    var cutoffHz: Float = 1.5f,
    var biasCutoffHz: Float = 0.01f,
    /** 이 가속도(m/s²)에서 오프셋이 최대(1.0)가 된다. 민감도 1.0 기준. */
    var fullScaleAccel: Float = 3.0f,
    var sensitivity: Float = 1.0f,
) {
    // 둘 다 0 에서 시작: 켜는 순간 차가 가속 중이어도 그 값을 '영점 오차'로 오인하지 않게.
    private val smooth = LowPass(cutoffHz, Vec3.ZERO)
    private val bias = LowPass(biasCutoffHz, Vec3.ZERO)
    private var lastNs = 0L

    var lastRide: RideAccel = RideAccel(0f, 0f)
        private set

    fun reset() {
        smooth.reset(); bias.reset(); lastNs = 0L; lastRide = RideAccel(0f, 0f)
    }

    fun process(linear: Vec3, gravity: Vec3, rotation: Int, timestampNs: Long): DotOffset {
        val dt = if (lastNs == 0L) 0f else ((timestampNs - lastNs) / 1e9f).coerceIn(0f, 0.5f)
        lastNs = timestampNs
        val ride = Orientation.toRide(linear, gravity, rotation) ?: return toOffset(lastRide)
        val raw = Vec3(ride.lateral, ride.longitudinal, 0f)
        smooth.cutoffHz = cutoffHz
        bias.cutoffHz = biasCutoffHz
        val b = bias.update(raw, dt)
        val f = smooth.update(raw - b, dt)
        lastRide = RideAccel(f.x, f.y)
        return toOffset(lastRide)
    }

    fun toOffset(r: RideAccel): DotOffset {
        val scale = sensitivity / fullScaleAccel
        // 관성: 점은 가속 방향의 반대로. 앞쪽 가속(+longitudinal) → 화면 아래(+y).
        return DotOffset(
            x = (-r.lateral * scale).coerceIn(-1f, 1f),
            y = (r.longitudinal * scale).coerceIn(-1f, 1f),
        )
    }
}

/** 기기 안에 남길 세션 요약 통계(원시 센서값은 저장하지 않는다). */
class SessionStats(private val movingThreshold: Float = 0.4f) {
    private val bins = IntArray(101) // 0.1 m/s² 간격, 마지막 칸 = 10 이상
    var samples = 0L; private set
    private var sum = 0.0
    var max = 0f; private set
    private var moving = 0L

    fun add(horizontalAccel: Float) {
        val a = if (horizontalAccel.isNaN()) 0f else horizontalAccel
        samples++
        sum += a
        if (a > max) max = a
        if (a >= movingThreshold) moving++
        bins[(a * 10f).toInt().coerceIn(0, 100)]++
    }

    val mean: Float get() = if (samples == 0L) 0f else (sum / samples).toFloat()
    val movingFraction: Float get() = if (samples == 0L) 0f else moving.toFloat() / samples

    fun percentile(p: Float): Float {
        if (samples == 0L) return 0f
        val target = kotlin.math.ceil(samples * p.toDouble()).toLong().coerceAtLeast(1)
        var acc = 0L
        for (i in bins.indices) {
            acc += bins[i]
            if (acc >= target) return (i + 1) / 10f
        }
        return 10f
    }
}

/** '움직일 때만 보이기' 판단: 임계값을 넘으면 보이고, holdMs 동안 조용하면 숨긴다. */
class AutoHide(var threshold: Float = 0.35f, var holdMs: Long = 4000) {
    private var lastActiveMs = Long.MIN_VALUE / 2
    fun update(magnitude: Float, nowMs: Long): Boolean {
        if (magnitude >= threshold) lastActiveMs = nowMs
        return nowMs - lastActiveMs <= holdMs
    }
}
