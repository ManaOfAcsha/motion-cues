package io.github.manaofacsha.ridedots.motion

import kotlin.math.abs
import kotlin.math.exp

/**
 * 2026-12-17 실험(기본 꺼짐): '자동 투명화'. 급한 커브·급제동 같은 큰 차량 움직임이 **감지되면**
 * 화면 속 가상 내용을 잠깐 옅게(투명하게) 해 바깥 실제 풍경을 보게 하고, 끝나면 되돌린다.
 * (예측은 아직 없음 — 감지만. 저역 필터·유지 시간 때문에 실제 시작보다 약 0.2~0.4초 늦게 켜진다 [추정].)
 *
 * 켜짐 조건(하나라도): 저역 필터한 좌우 가속 |lat| ≥ [enterLat], 앞뒤 가속 |lon| ≥ [enterLon], 회전 속도 ≥ [enterYaw].
 * 꺼짐: 모든 값이 켜짐 기준의 [exitRatio] 아래로 [holdMs] 동안 머물러야(히스테리시스 + 최소 유지).
 * 켜진 뒤 최소 [minOnMs] 는 유지한다(깜빡임 방지). 투명도는 [fadeTauSec] 로 부드럽게 바뀐다(약 300 ms 에 95%).
 * 숫자는 모두 [추정] — 실제 주행 기록으로 다시 맞춰야 한다. 직진·일반 가속(≈1.5 m/s²)에서는 켜지지 않게 잡았다.
 */
class SeeThroughDetector(
    var enterLat: Float = 2.2f,
    var enterLon: Float = 2.8f,
    var enterYaw: Float = 0.30f,
    var exitRatio: Float = 0.6f,
    var holdMs: Long = 800L,
    var minOnMs: Long = 1500L,
    var smoothTauSec: Float = 0.15f,
    var fadeTauSec: Float = 0.10f,
) {
    /** 지금 투명화 중인지(판정) */
    var active = false; private set
    /** 0 = 평소, 1 = 최대 투명(부드럽게 바뀌는 값) */
    var level = 0f; private set
    /** 켜진 횟수(이번 세션) */
    var triggerCount = 0; private set
    var lat = 0f; private set
    var lon = 0f; private set
    var yaw = 0f; private set

    private var lastNs = 0L
    private var onSinceMs = 0L
    private var quietSinceMs = Long.MIN_VALUE

    fun reset() { active = false; level = 0f; lastNs = 0L; lat = 0f; lon = 0f; yaw = 0f; quietSinceMs = Long.MIN_VALUE; triggerCount = 0 }

    /** 반환: 이번 샘플에서 상태가 바뀌었으면 true(켜짐/꺼짐). */
    fun update(lateral: Float, longitudinal: Float, yawRate: Float, timestampNs: Long, nowMs: Long): Boolean {
        val dt = if (lastNs == 0L) 0f else ((timestampNs - lastNs) / 1e9f).coerceIn(0f, 0.5f)
        lastNs = timestampNs
        val k = if (dt > 0f) 1f - exp(-dt / smoothTauSec) else 1f
        lat += (lateral - lat) * k; lon += (longitudinal - lon) * k; yaw += (abs(yawRate) - yaw) * k
        val strong = abs(lat) >= enterLat || abs(lon) >= enterLon || yaw >= enterYaw
        val calm = abs(lat) < enterLat * exitRatio && abs(lon) < enterLon * exitRatio && yaw < enterYaw * exitRatio
        var changed = false
        if (!active) {
            if (strong) { active = true; onSinceMs = nowMs; quietSinceMs = Long.MIN_VALUE; triggerCount++; changed = true }
        } else {
            if (!calm) quietSinceMs = Long.MIN_VALUE
            else if (quietSinceMs == Long.MIN_VALUE) quietSinceMs = nowMs
            if (quietSinceMs != Long.MIN_VALUE && nowMs - quietSinceMs >= holdMs && nowMs - onSinceMs >= minOnMs) {
                active = false; changed = true
            }
        }
        val target = if (active) 1f else 0f
        level = if (dt > 0f) level + (target - level) * (1f - exp(-dt / fadeTauSec)) else target
        if (abs(level - target) < 0.01f) level = target
        return changed
    }
}
