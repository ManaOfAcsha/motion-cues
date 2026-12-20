package io.github.manaofacsha.ridedots.context

/**
 * v0.17.x '창밖 멀리 보기' 알림의 시계(기본 꺼짐 — 설정에서 켠 사람만).
 *
 * 근거: 바깥(앞길)이 잘 보일수록 멀미가 적었다(코치 승객 3,256명, Turner & Griffin 1999 — 약 3배 차이).
 * 순위표 1위 대책이다(docs/research/alt_remedies_2026-12.md §1·§9). 폰 화면만 계속 보면 바깥 기준을 잃는다 [추정].
 *
 * 규칙(센서 보정 데이터가 필요 없는 시간 규칙만):
 *  - 차·기차·배로 보이는 동안 화면이 켜져 있으면 '계속 본 시간'을 센다.
 *  - 그 시간이 [intervalMs] 에 닿으면 한 번 알리고 0부터 다시 센다.
 *  - 화면이 [breakMs] 넘게 꺼져 있었으면 이미 눈을 쉰 것으로 보고 0으로 되돌린다.
 *  - 걷기·멈춤·확인 중에는 세지 않는다(되돌리지도 않는다).
 *  - 다른 알림(멀미 미리 알림 — 이미 '앞쪽 바깥을 보세요'라고 말한다)이 나가면 [postpone] 으로 0부터.
 * 1초마다 부르는 것을 가정한다. 시계가 크게 건너뛰면(잠자기 등) 한 번에 [MAX_STEP_MS] 까지만 센다.
 */
class LookAwayTimer(
    val intervalMs: Long = DEFAULT_INTERVAL_MS,
    val breakMs: Long = DEFAULT_BREAK_MS,
) {
    private var lastMs = Long.MIN_VALUE
    private var offMs = 0L

    /** 화면을 켜고 탈것 안에서 계속 본 시간(ms) */
    var watchedMs = 0L
        private set

    fun reset() { lastMs = Long.MIN_VALUE; offMs = 0L; watchedMs = 0L }

    /** 방금 비슷한 안내가 나갔으니 처음부터 다시 센다. */
    fun postpone() { watchedMs = 0L }

    /** @return 지금 알릴 때면 true(그 즉시 0부터 다시 센다) */
    fun tick(nowMs: Long, screenOn: Boolean, inVehicle: Boolean): Boolean {
        val dt = if (lastMs == Long.MIN_VALUE) 0L else (nowMs - lastMs).coerceIn(0L, MAX_STEP_MS)
        lastMs = nowMs
        if (!screenOn) {
            offMs += dt
            if (offMs >= breakMs) watchedMs = 0L
            return false
        }
        offMs = 0L
        if (!inVehicle) return false
        watchedMs += dt
        if (watchedMs >= intervalMs) { watchedMs = 0L; return true }
        return false
    }

    companion object {
        const val DEFAULT_INTERVAL_MS = 15 * 60_000L
        const val DEFAULT_BREAK_MS = 20_000L
        const val MAX_STEP_MS = 5_000L
    }
}
