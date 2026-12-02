package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import android.content.Context
import io.github.manaofacsha.ridedots.Prefs
import java.io.File

/**
 * 기기 안 AI 세 가지(예보·맞춤 찾기·탈것 개인 보정)의 안드로이드 쪽 입구. 계산은 모두 이 폰 안에서, 클라우드 호출 없음.
 * 기록 파일이 바뀔 때만 다시 학습한다(탑승 80번이어도 수 ms).
 */
object Ai {
    data class Snapshot(
        val rides: List<RideRecord>,
        val reliability: Map<Signal, SignalReliability.Stat>,
        val trained: Forecast.Trained,
        val bandit: Bandit.State,
    ) {
        val weight: (Signal) -> Double get() = { reliability[it]?.mean ?: 0.0 }
    }

    @Volatile private var cache: Pair<Long, Snapshot>? = null

    fun store(ctx: Context) = AiStore(File(ctx.applicationContext.filesDir, AiStore.FILE_NAME))

    fun snapshot(ctx: Context): Snapshot {
        val f = store(ctx).file
        val stamp = if (f.exists()) f.lastModified() * 31 + f.length() else 0L
        cache?.let { if (it.first == stamp && !dirty) return it.second }
        dirty = false
        val s = compute(store(ctx).readAll())
        cache = stamp to s
        return s
    }

    fun compute(rides: List<RideRecord>): Snapshot {
        val rel = SignalReliability.estimate(rides)
        val w: (Signal) -> Double = { rel[it]?.mean ?: 0.0 }
        return Snapshot(rides, rel, Forecast.train(rides, w), Bandit.state(rides, Remedy.entries, w))
    }

    /** 기록이 바뀌었으니 다음에 다시 배우라는 표시(가진 값은 그동안 계속 보여 준다 — 화면이 빈 상태로 깜빡이지 않게) */
    fun invalidate() { dirty = true }
    @Volatile private var dirty = false

    private val exec by lazy { java.util.concurrent.Executors.newSingleThreadExecutor() }
    private val main by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    @Volatile private var computing = false
    private val EMPTY by lazy { compute(emptyList()) }

    /**
     * 화면용: 기다리지 않는다. 최신이면 바로, 아니면 지금 가진 것(없으면 빈 상태)을 주고 백그라운드에서 다시 배워
     * 끝나면 [onUpdated] 를 메인 스레드에서 부른다(레드팀 ML M2 — 1초마다 화면 갱신 중 메인 스레드에서 학습하던 문제).
     */
    fun latest(ctx: Context, onUpdated: () -> Unit): Snapshot {
        val f = store(ctx).file
        val stamp = if (f.exists()) f.lastModified() * 31 + f.length() else 0L
        val c = cache
        if (c != null && c.first == stamp && !dirty) return c.second
        if (!computing) {
            computing = true
            val app = ctx.applicationContext
            exec.execute {
                try { runCatching { snapshot(app) } } finally { computing = false }
                main.post(onUpdated)
            }
        }
        return c?.second ?: EMPTY
    }

    fun clear(ctx: Context) { store(ctx).clear(); cache = null }

    /** 맞춤 찾기를 지금 쉬어야 하는 이유(없으면 null) */
    fun tailorPause(p: Prefs): String? = when {
        p.systemDots -> T.r("안드로이드 시스템 점을 쓰는 중이라 맞는 완화법 찾기는 쉬어요. 멀미 예보는 계속해요.",
            "Using Android's system dots, so What helps me is paused. The sickness forecast keeps running.")
        // v0.14.0: 점 켬/끔 비교를 없앴으므로(회장 지시) 그 때문에 맞춤 찾기를 쉬는 일도 없다.
        else -> null
    }

    /** 맞춤 찾기를 쓰지 않을 때, 사용자가 고른 설정을 완화법으로 이름 붙인다(기록·비교용). */
    fun currentRemedy(p: Prefs): Remedy = when {
        p.depthDots -> Remedy.DEPTH
        p.horizon -> Remedy.HORIZON
        else -> Remedy.UNIFORM
    }
}
