package io.github.manaofacsha.ridedots.context

import java.util.TimeZone
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sin

/**
 * 2026-12-17 실험(기본 꺼짐): '바깥이 잘 안 보임' 정도(0..1) — 밤(시계 + 기기 안 태양 계산) 또는 터널(주변 밝기 급감).
 * 인터넷·위치 권한을 쓰지 않는다. 위치는 시간대 이름으로 대략 정한다(표에 없으면 시간대 오프셋 × 15° 경도, 위도 40°).
 *
 * 핵심은 '자연스러움'(회장 지시): 출력은 느린 시간 상수(올라갈 때 [riseTauSec], 내려갈 때 [fallTauSec])로만 바뀌고,
 * 밤은 해 높이 +3° → -8° 사이를 부드럽게 잇는다(박명 구간, 딱 끊기지 않음).
 * 터널은 짧은 그늘·다리 밑에 깜빡이지 않게 '기준 밝기 대비 [dropRatio] 배 이상 어두움'이 [enterMs] 이상 이어져야 켜지고,
 * 기준의 1/[exitRatio] 까지 회복이 [exitMs] 이어져야 꺼진다. 근접 센서가 가려짐(주머니·손)을 알리면 밝기 값은 무시한다.
 * 숫자는 모두 [추정] — 실제 주행 기록으로 다시 맞춰야 한다.
 */
class OutsideVisibility(
    var dropRatio: Float = 8f,
    var exitRatio: Float = 3f,
    var enterMs: Long = 2500L,
    var exitMs: Long = 1500L,
    var riseTauSec: Float = 3f,
    var fallTauSec: Float = 10f,
    /** 기준 밝기 시간 상수: 짧게(4초) 둬서 "몇 초 안의 급감"만 터널로 본다 — 해질녘처럼 서서히 어두워지는 것은 기준이 따라가 터널이 아니다. */
    var baselineTauSec: Float = 4f,
    var fastTauSec: Float = 0.5f,
) {
    /** 부드럽게 한 최종값 0..1 */
    var factor = 0f; private set
    var night = 0f; private set
    var tunnel = false; private set
    /** 밝기 단서의 믿음 정도 0..1(기준 밝기가 이미 어두우면 주머니일 수도 있어 낮춤) */
    var lightConfidence = 0f; private set
    var lux = Float.NaN; private set
    var baselineLux = Float.NaN; private set
    var covered = false; private set
    var tunnelCount = 0; private set

    private var fastLog = Float.NaN
    private var baseLog = Float.NaN
    private var darkSinceMs = Long.MIN_VALUE
    private var brightSinceMs = Long.MIN_VALUE
    private var lastLightNs = 0L
    private var lastUpdateMs = Long.MIN_VALUE

    fun reset() {
        factor = 0f; night = 0f; tunnel = false; lightConfidence = 0f; lux = Float.NaN; baselineLux = Float.NaN
        fastLog = Float.NaN; baseLog = Float.NaN; darkSinceMs = Long.MIN_VALUE; brightSinceMs = Long.MIN_VALUE
        lastLightNs = 0L; lastUpdateMs = Long.MIN_VALUE; covered = false; tunnelCount = 0
    }

    fun onProximity(near: Boolean) { covered = near }

    /** 주변 밝기(lux). 반환: 터널 상태가 바뀌었으면 true. */
    fun onLight(luxValue: Float, timestampNs: Long, nowMs: Long): Boolean {
        if (covered) { lastLightNs = timestampNs; return false }
        val l = ln(luxValue.coerceAtLeast(0.5f))
        lux = luxValue
        val dt = if (lastLightNs == 0L) 0f else ((timestampNs - lastLightNs) / 1e9f).coerceIn(0f, 2f)
        lastLightNs = timestampNs
        if (fastLog.isNaN()) { fastLog = l; baseLog = l }
        else if (dt > 0f) {
            fastLog += (l - fastLog) * (1f - exp(-dt / fastTauSec))
            // 터널 안에서는 기준을 얼려 둔다(어둠에 기준이 끌려 내려가면 터널이 '끝난' 것처럼 보인다).
            if (!tunnel) baseLog += (fastLog - baseLog) * (1f - exp(-dt / baselineTauSec))
        }
        baselineLux = kotlin.math.exp(baseLog)
        // 기준이 이미 어두우면(실내·주머니·밤) 비율 단서를 덜 믿는다: 기준 ≥ 1000 lux 면 1, 50 lux 이하면 0.
        lightConfidence = ((baseLog - ln(50f)) / (ln(1000f) - ln(50f))).coerceIn(0f, 1f)
        val ratio = exp(baseLog - fastLog)
        var changed = false
        if (!tunnel) {
            if (ratio >= dropRatio && lightConfidence > 0f) {
                if (darkSinceMs == Long.MIN_VALUE) darkSinceMs = nowMs
                if (nowMs - darkSinceMs >= enterMs) { tunnel = true; tunnelCount++; brightSinceMs = Long.MIN_VALUE; changed = true }
            } else darkSinceMs = Long.MIN_VALUE
        } else {
            if (ratio <= exitRatio) {
                if (brightSinceMs == Long.MIN_VALUE) brightSinceMs = nowMs
                if (nowMs - brightSinceMs >= exitMs) { tunnel = false; darkSinceMs = Long.MIN_VALUE; changed = true }
            } else brightSinceMs = Long.MIN_VALUE
        }
        return changed
    }

    /** 1초에 여러 번 불러도 된다. [epochMs] 지금 시각, [tz] 시간대. */
    fun update(epochMs: Long, tz: TimeZone, nowMs: Long) {
        night = nightFactor(Solar.elevationDeg(epochMs, tz))
        val tun = if (tunnel) lightConfidence.coerceAtLeast(0.6f) else 0f
        val target = maxOf(night, tun)
        if (lastUpdateMs == Long.MIN_VALUE) { factor = target; lastUpdateMs = nowMs; return }
        val dt = ((nowMs - lastUpdateMs) / 1000f).coerceIn(0f, 5f)
        lastUpdateMs = nowMs
        val tau = if (target > factor) riseTauSec else fallTauSec
        factor += (target - factor) * (1f - exp(-dt / tau))
    }

    companion object {
        /** 해 높이 → 밤 정도: +3° 이상 0, -8° 이하 1, 사이는 부드러운 곡선(smoothstep). */
        fun nightFactor(elevDeg: Double): Float {
            val t = ((3.0 - elevDeg) / 11.0).coerceIn(0.0, 1.0)
            return (t * t * (3 - 2 * t)).toFloat()
        }
    }
}

/** 기기 안 간이 태양 높이 계산(NOAA 근사, 오차 약 1° 안팎 — 밤/낮 구분에는 충분 [추정]). */
object Solar {
    /** 시간대 이름 → 대략 위치(위도, 경도). 없으면 (40, 오프셋×15). */
    private val ZONES = mapOf(
        "Asia/Seoul" to (37.5 to 127.0), "Asia/Tokyo" to (35.7 to 139.7), "Asia/Shanghai" to (31.2 to 121.5),
        "America/New_York" to (40.7 to -74.0), "America/Los_Angeles" to (34.0 to -118.2), "Europe/London" to (51.5 to -0.1),
        "Europe/Berlin" to (52.5 to 13.4), "Europe/Paris" to (48.9 to 2.35), "Australia/Sydney" to (-33.9 to 151.2),
    )

    fun location(tz: TimeZone, epochMs: Long): Pair<Double, Double> =
        ZONES[tz.id] ?: (40.0 to (tz.getOffset(epochMs) / 3_600_000.0 * 15.0))

    fun elevationDeg(epochMs: Long, tz: TimeZone): Double {
        val (lat, lon) = location(tz, epochMs)
        return elevationDeg(epochMs, lat, lon)
    }

    fun elevationDeg(epochMs: Long, latDeg: Double, lonDeg: Double): Double {
        val days = epochMs / 86_400_000.0 + 2440587.5 - 2451545.0 // J2000 기준 일수
        val g = Math.toRadians((357.529 + 0.98560028 * days) % 360)
        val q = (280.459 + 0.98564736 * days) % 360
        val lambda = Math.toRadians(q + 1.915 * sin(g) + 0.020 * sin(2 * g))
        val eps = Math.toRadians(23.439 - 0.00000036 * days)
        val decl = asin(sin(eps) * sin(lambda))
        val ra = kotlin.math.atan2(cos(eps) * sin(lambda), cos(lambda))
        val gmst = (18.697374558 + 24.06570982441908 * days) % 24 // 시
        val ha = Math.toRadians(gmst * 15 + lonDeg) - ra
        val lat = Math.toRadians(latDeg)
        return Math.toDegrees(asin(sin(lat) * sin(decl) + cos(lat) * cos(decl) * cos(ha)))
    }

}
