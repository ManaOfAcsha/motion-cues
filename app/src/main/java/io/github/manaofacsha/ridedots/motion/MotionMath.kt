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

    fun set(v: Vec3) { state = v }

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
        // v0.2.0 수정: v0.1.0 은 1 과 3 이 뒤바뀌어 가로 화면에서 점이 반대로 움직였다.
        // ROTATION_90 = 기기를 반시계로 눕힘(윗변이 왼쪽): 화면 오른쪽 = 기기 -y, 화면 위 = 기기 +x.
        // (안드로이드 AccelerometerPlay 예제의 x = -v[1], y = v[0] 과 같은 매핑)
        1 -> Pair(-Vec3.Y, Vec3.X)
        2 -> Pair(-Vec3.X, -Vec3.Y)   // 거꾸로
        3 -> Pair(Vec3.Y, -Vec3.X)    // 시계 방향으로 눕힘(윗변이 오른쪽)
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
        var forward: Vec3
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
        // 자세가 특이 구간 경계를 넘나들 때 앞/오른쪽이 180° 뒤집히지 않도록
        // "화면 뒷면 + 화면 위쪽" 의 수평 성분을 기준 방향으로 삼아 부호를 맞춘다.
        val ref = horizontal(-Vec3.Z + sUp, up)
        if (ref.norm() >= 0.2f && (forward dot ref) < 0f) {
            forward = -forward
            right = -right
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
    var cutoffHz: Float = Defaults.CUTOFF_HZ,
    var biasCutoffHz: Float = 0.01f,
    /**
     * 영점 오차는 '조용할 때'만 학습한다(v0.2.0). 이 값(m/s²)보다 큰 가속은 실제 차량 움직임으로 보고
     * 영점 추정에 넣지 않는다 — 긴 커브·긴 제동 뒤에 점이 반대로 쏠리는 현상(v0.1.0 결함) 방지.
     */
    var biasGate: Float = 0.4f,
    /**
     * 영점 추정의 최대 크기(m/s²). 실제 센서 영점 오차는 보통 이보다 작다 [추정].
     * v0.2.2: 0.5 → 0.3. 반드시 biasGate 보다 작아야 한다. v0.2.0~0.2.1 은 0.5 > 0.4 라서, 완만하게 커지는 긴 커브 뒤
     * 영점이 0.5 근처까지 따라가면 차가 멈춘 뒤(가속 0)에도 |0 - 0.5| > 0.4 라 다시는 학습하지 못했다.
     * 그 결과 점이 한쪽으로 치우친 채 고정되고, 가속 크기 0.5 가 '움직이는 중'으로 판정돼 자동 숨김도 안 됐다
     * (JVM 시뮬레이션으로 재현 — StuckDotsSimulationTest).
     */
    var biasMax: Float = 0.3f,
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

    /** 현재 영점 추정 크기(m/s²). 진단 화면용. */
    val biasMagnitude: Float get() = bias.value.norm()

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
        val b = if ((raw - bias.value).norm() < biasGate) bias.update(raw, dt) else bias.value
        // 불변식: 영점 크기 < 게이트. 그래야 '가속 0'(정차·등속)은 언제나 게이트 안이라 영점이 0 쪽으로 돌아온다.
        val maxB = minOf(biasMax, biasGate * 0.75f)
        if (b.norm() > maxB) bias.set(b.normalized() * maxB)
        val f = smooth.update(raw - bias.value, dt)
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
class SessionStats(private val movingThreshold: Float = Defaults.MOVING_THRESHOLD) {
    private val bins = IntArray(101) // 0.1 m/s² 간격, 마지막 칸 = 10 이상
    var samples = 0L; private set
    private var sum = 0.0
    var max = 0f; private set
    private var moving = 0L
    private var visible = 0L

    fun add(horizontalAccel: Float, cuesVisible: Boolean = false) {
        val a = if (horizontalAccel.isNaN()) 0f else horizontalAccel
        samples++
        if (cuesVisible) visible++
        sum += a
        if (a > max) max = a
        if (a >= movingThreshold) moving++
        bins[(a * 10f).toInt().coerceIn(0, 100)]++
    }

    val mean: Float get() = if (samples == 0L) 0f else (sum / samples).toFloat()
    val movingFraction: Float get() = if (samples == 0L) 0f else moving.toFloat() / samples
    /** 점이 실제로 화면에 보였던 샘플 비율(자동 숨김·손 움직임 억제 반영). */
    val visibleFraction: Float get() = if (samples == 0L) 0f else visible.toFloat() / samples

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

/**
 * '움직일 때만 보이기' 판단: 임계값을 넘으면 보이고, holdMs 동안 조용하면 숨긴다.
 * v0.2.0: 4초 → 30초. 4초면 신호대기·정속 주행마다 점이 꺼졌다 켜지고, 다시 나타날 때 이미 출발이 시작된 뒤라
 * 가장 중요한 첫 순간을 놓친다. 애플 '자동' 모드 불만(덜컹거림에 꺼짐)도 참고 [추정: 30초].
 */
class AutoHide(var threshold: Float = Defaults.MOVING_THRESHOLD, var holdMs: Long = Defaults.AUTOHIDE_HOLD_MS) {
    private var lastActiveMs = Long.MIN_VALUE / 2
    /** 켠 직후처럼 '지금 움직였다'고 간주해 holdMs 동안 보이게 한다(켜졌는지 바로 확인할 수 있게). */
    fun poke(nowMs: Long) { lastActiveMs = nowMs }
    fun update(magnitude: Float, nowMs: Long): Boolean {
        if (magnitude >= threshold) lastActiveMs = nowMs
        return nowMs - lastActiveMs <= holdMs
    }
}

/** 여러 곳에서 같이 쓰는 기본 상수. 근거는 docs/RESEARCH.md '기본값 검증' 표. */
object Defaults {
    /** 저역 필터 차단 주파수. 2 Hz ≈ 지연 80 ms (F-Droid Vehicle Motion Cues 의 τ 0.08 s 와 같은 수준). */
    const val CUTOFF_HZ = 2.0f
    /** '움직임'으로 볼 수평 가속(m/s²). 통계와 자동 숨김이 같은 값을 쓴다 [추정]. */
    const val MOVING_THRESHOLD = 0.3f
    const val AUTOHIDE_HOLD_MS = 30_000L
    /** 손으로 폰을 돌리는 것으로 볼 회전 속도(rad/s). 차량 회전은 대개 0.5 rad/s 미만 [추정]. */
    const val HAND_GYRO_RAD_S = 1.2f
}

/**
 * 손 움직임 억제: 자이로가 빠른 회전(폰을 들거나 돌림)을 보이면 점 이동을 잠시 0 쪽으로 줄인다.
 * 손으로 폰을 움직일 때 생기는 1~5 m/s² 가속이 '차가 움직인 것처럼' 점을 크게 흔드는 것을 막는다.
 * gain 은 시간 기준으로 부드럽게 바뀐다(갑자기 튀지 않게).
 */
class HandMotionGuard(
    var gyroThreshold: Float = Defaults.HAND_GYRO_RAD_S,
    var holdMs: Long = 500,
    /** gain 이 0↔1 로 바뀌는 데 걸리는 시간(ms). */
    var rampMs: Long = 300,
) {
    private var lastFastMs = Long.MIN_VALUE / 2
    private var lastMs = Long.MIN_VALUE
    var gain = 1f; private set

    fun onGyro(rateRadS: Float, nowMs: Long) {
        if (rateRadS >= gyroThreshold) lastFastMs = nowMs
    }

    fun suppressedAt(nowMs: Long): Boolean = nowMs - lastFastMs <= holdMs

    fun update(nowMs: Long): Float {
        val target = if (suppressedAt(nowMs)) 0f else 1f
        val dt = if (lastMs == Long.MIN_VALUE) 0L else (nowMs - lastMs).coerceIn(0L, 1000L)
        lastMs = nowMs
        val step = dt.toFloat() / rampMs
        gain = if (target > gain) minOf(target, gain + step) else maxOf(target, gain - step)
        return gain
    }
}

/** 시간 기준 페이드(센서 주기와 무관하게 같은 속도로 나타나고 사라짐). */
class Fader(var tauSec: Float = 0.25f) {
    var value = 0f; private set
    fun update(target: Float, dtSec: Float): Float {
        if (dtSec <= 0f) return value
        val k = 1f - kotlin.math.exp(-dtSec / tauSec)
        value += (target - value) * k
        if (kotlin.math.abs(value - target) < 0.01f) value = target
        return value
    }
}

/**
 * 연구 기록: 탑승 조건을 무작위 블록으로 배정한다. 선택 편향·순서 효과 완화.
 * v0.2.2: 블록 크기를 4 또는 6 으로 무작위(반반 균형). 크기가 고정된 4 이면 마지막 칸이 미리 보여 참여자가
 * '이번엔 숨김이니 안 켜야지' 하고 고를 수 있었다.
 */
object ConditionSchedule {
    /** true = 점 보이기. */
    fun newBlock(random: kotlin.random.Random): List<Boolean> {
        val half = if (random.nextBoolean()) 2 else 3
        return (List(half) { true } + List(half) { false }).shuffled(random)
    }

    fun encode(block: List<Boolean>) = block.joinToString("") { if (it) "1" else "0" }
    fun decode(s: String?): List<Boolean> = s.orEmpty().filter { it == '0' || it == '1' }.map { it == '1' }
}
