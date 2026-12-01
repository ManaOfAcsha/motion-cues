package io.github.manaofacsha.ridedots.ui

/**
 * 호흡 박자(순수 로직, JVM 테스트 대상). 들이쉬기 4초 · 내쉬기 6초 = 한 번에 10초 = 분당 6회.
 * 근거: 조절 호흡 연구(Yen Pik Sang 등 2003, N=12, 실제 흔들림 / Stromberg 등 2015, N=43, VR — 분당 6회 영상) — 강도 약함~보통.
 * 내쉬기를 길게 하는 것은 흔한 느린 호흡 지도법을 따른 [추정].
 */
object BreathPacer {
    const val INHALE_MS = 4_000L
    const val EXHALE_MS = 6_000L
    const val CYCLE_MS = INHALE_MS + EXHALE_MS

    data class Phase(val inhale: Boolean, /** 0..1 원 크기(0 = 가장 작음) */ val size: Float, val secondsLeft: Int)

    fun at(elapsedMs: Long): Phase {
        val t = ((elapsedMs % CYCLE_MS) + CYCLE_MS) % CYCLE_MS
        return if (t < INHALE_MS) {
            val x = t.toFloat() / INHALE_MS
            Phase(true, ease(x), ((INHALE_MS - t + 999) / 1000).toInt())
        } else {
            val x = (t - INHALE_MS).toFloat() / EXHALE_MS
            Phase(false, 1f - ease(x), ((CYCLE_MS - t + 999) / 1000).toInt())
        }
    }

    /** 부드러운 시작·끝(코사인) */
    private fun ease(x: Float) = (0.5f - 0.5f * kotlin.math.cos(Math.PI.toFloat() * x.coerceIn(0f, 1f)))

    val perMinute: Float get() = 60_000f / CYCLE_MS
}
