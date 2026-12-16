package io.github.manaofacsha.ridedots.motion

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.exp
import kotlin.math.sqrt

/**
 * 인공 수평선(v0.4.0, 선택 기능). 화면 좌우 가장자리 띠에 짧은 선을 하나씩 그려, 두 선을 이은 가상의 선이
 * '진짜 수평'(지구 기준)과 나란하도록 기울이고 올리고 내린다. 배·기차처럼 느리게 흔들릴 때 눈에 지구 기준을 준다.
 * 근거: Tal 등 2012(선박, 인공 수평선), Bos 등 2005(지구 고정 외부 시야) — 강도 약함~보통. docs/EFFICACY.md A-4.
 *
 * 중력 센서(TYPE_GRAVITY, 자이로 융합)로 화면이 수평에서 얼마나 돌았는지(롤)·앞뒤로 얼마나 숙였는지(피치)를 구한다.
 * 화면 전체를 덮는 창은 쓰지 않는다(다른 앱 터치를 막지 않기 위해 — v0.2.0 결정 유지).
 */
object Horizon {
    data class Pose(
        /** 화면 롤(rad). 0 = 화면 가로축이 수평. +면 화면이 시계 방향으로 돈 것(오른쪽이 내려감) */
        val roll: Float,
        /** 화면 피치(rad). 0 = 화면이 수직으로 서 있음, +면 화면이 하늘 쪽을 향함 */
        val pitch: Float,
        /** 폰이 너무 눕거나(평평) 거꾸로라 수평선을 정할 수 없으면 false */
        val valid: Boolean,
    )

    /** 이 각도보다 눕히면(화면이 거의 하늘을 향하면) 수평선을 숨긴다 [추정]. */
    const val MAX_PITCH_RAD = (70.0 * PI / 180.0).toFloat()
    /** 이보다 많이 돌리면(옆으로 눕힘 등) 숨긴다. 화면 회전이 따라오기 전 잠깐의 자세 [추정]. */
    const val MAX_ROLL_RAD = (45.0 * PI / 180.0).toFloat()

    fun pose(gravity: Vec3, rotation: Int): Pose {
        val n = gravity.norm()
        if (n < 1f) return Pose(0f, 0f, false)
        val (sRight, sUp) = Orientation.screenAxes(rotation)
        val gx = gravity dot sRight
        val gy = gravity dot sUp
        val inPlane = sqrt(gx * gx + gy * gy)
        // 중력은 '위'를 가리킨다(정지 시 +9.8). 화면 위쪽 축과 위 방향이 이루는 각 = 롤.
        // 화면을 시계 방향으로 θ 돌리면 위 방향은 화면 기준 (-sinθ, cosθ) → roll = atan2(-gx, gy) = θ.
        val roll = atan2(-gx, gy)
        val pitch = atan2(gravity.z, inPlane)
        val valid = abs(pitch) < MAX_PITCH_RAD && abs(roll) < MAX_ROLL_RAD && gy > 0f
        return Pose(roll, pitch, valid)
    }

    /**
     * 화면 좌표(픽셀, y 아래로 +)에서 수평선 위 점의 y. 화면 가운데(cx, cy) 를 지난다.
     * 화면이 시계 방향으로 돌면(오른쪽이 내려가면) 지구 수평선은 화면에서 오른쪽이 '올라가' 보인다.
     */
    fun yAt(x: Float, cx: Float, cy: Float, roll: Float): Float = cy - (x - cx) * kotlin.math.tan(roll)
}

/**
 * 수평선 상태 추적: 롤은 그대로(살짝 부드럽게), 피치는 '평소 자세'(느린 평균)와의 차이만 쓴다.
 * 사람마다 폰을 드는 각도가 달라서, 피치를 그대로 쓰면 선이 화면 밖으로 나간다. 흔들림(배의 앞뒤 끄덕임)만 보이게.
 */
class HorizonTracker(
    /** 롤·피치 잡음 제거(초). 센서 융합 중력은 이미 부드러워 짧게 [추정]. */
    var smoothTauSec: Float = 0.08f,
    /** 평소 자세(피치) 평균의 시간 상수(초). 배의 끄덕임(주기 5~10초)보다 길게 [추정]. */
    var baselineTauSec: Float = 12f,
) {
    var roll = 0f; private set
    var pitchDev = 0f; private set
    var valid = false; private set
    /** 부드럽게 한 절대 피치(rad). 지구 고정 수평선(XR 실험)용 — 평소 자세를 빼지 않는다. */
    val pitchAbs: Float get() = pitch
    private var pitch = 0f
    private var baseline = Float.NaN
    private var lastNs = 0L

    fun reset() { valid = false; baseline = Float.NaN; lastNs = 0L; roll = 0f; pitchDev = 0f }

    fun update(gravity: Vec3, rotation: Int, timestampNs: Long) {
        val p = Horizon.pose(gravity, rotation)
        val dt = if (lastNs == 0L) 0f else ((timestampNs - lastNs) / 1e9f).coerceIn(0f, 0.5f)
        lastNs = timestampNs
        if (!p.valid) { valid = false; return }
        if (!valid || baseline.isNaN()) {
            roll = p.roll; pitch = p.pitch
            if (baseline.isNaN()) baseline = p.pitch
        } else if (dt > 0f) {
            val k = 1f - exp(-dt / smoothTauSec)
            roll += (p.roll - roll) * k
            pitch += (p.pitch - pitch) * k
            baseline += (pitch - baseline) * (1f - exp(-dt / baselineTauSec))
        }
        valid = true
        pitchDev = (pitch - baseline).coerceIn(-MAX_DEV, MAX_DEV)
    }

    companion object {
        /** 피치 차이 최대(rad, 약 17°). 이보다 크면 선이 끝에 붙어 있게 */
        const val MAX_DEV = 0.3f
    }
}

/**
 * 2026-12-17 XR 시제품(실험, 기본 꺼짐): **지구 고정** 가상 수평선 위치.
 * 근거: Hemmerich 등 2020 — 지구(세계) 기준으로 고정된 수평선만 멀미를 줄였고, 머리에 붙어 같이 움직이는 선은 효과가 없었다.
 * 그래서 차량 가속으로 '흔들리는' 선이 아니라, 중력(자세)으로 구한 롤·피치만큼 **반대로** 돌리고 밀어
 * 실제 지평선이 보일 자리와 겹치게 그린다. 롤: 화면이 시계 방향으로 돌면 선은 반시계(오른쪽이 올라감).
 * 피치: 화면이 하늘 쪽(+)을 보면 지평선은 화면에서 아래(+y)로.
 */
object HorizonLine {
    data class Placement(val cy: Float, val roll: Float)

    /** [h] 화면 높이(px), [pitch] 절대 피치(rad), [pxPerRad] 화면 1 rad 이 몇 px 인지. cy 는 화면 안(5~95%)으로 제한. */
    fun place(h: Float, roll: Float, pitch: Float, pxPerRad: Float): Placement =
        Placement((h / 2f + pitch * pxPerRad).coerceIn(h * 0.05f, h * 0.95f), roll)
}
