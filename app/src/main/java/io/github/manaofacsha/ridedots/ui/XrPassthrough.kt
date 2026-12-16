package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.xr.runtime.Session
import androidx.xr.runtime.SessionCreateSuccess
import androidx.xr.scenecore.SpatialCapability
import androidx.xr.scenecore.SpatialEnvironment
import androidx.xr.scenecore.scene
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * 2026-12-17 XR 시제품 L2: 자동 투명화 동안 안드로이드 XR 의 통과 화면(passthrough, 바깥 실제 풍경) 불투명도 선호값을 올리고 끝나면 지운다.
 *
 * API(androidx.xr.scenecore 1.0.0 소스로 확인):
 *  - 세션: `Session.create(context, coroutineContext, lifecycleOwner)`(suspend) → `SessionCreateSuccess.session`
 *  - 값: `session.scene.spatialEnvironment.preferredPassthroughOpacity = 0..1`, 지우기 = `SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE`
 *  - 실제 보이는 값: `currentPassthroughOpacity` (시스템이 덮어쓸 수 있음)
 *  - 문서: 앱에 `SpatialCapability.PASSTHROUGH_CONTROL` 이 있을 때 대체로 반영. Home Space 2D 창에는 보통 없다 → Full Space 요청 필요할 수 있음.
 * 이 앱 화면(MainActivity)은 android.app.Activity 라 LifecycleOwner 가 아니어서, 화면 생명주기를 따라가는 작은 owner 를 직접 만든다.
 * XR 기기 + '자동 투명화' 실험을 켠 경우에만 세션을 만든다(폰에서는 아무것도 하지 않는다).
 */
class XrPassthrough(private val activity: Activity) : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry
    private val scope = MainScope()
    private var session: Session? = null
    private var creating = false
    private var failed = false
    private var lastPref = Float.NaN
    private var lastLogMs = 0L
    private var lastSetMs = 0L
    private val opacityListener = java.util.function.Consumer<Float> { v ->
        val now = SystemClock.elapsedRealtime()
        Log.i(TAG, "changed current=$v t=$now sinceSet=${now - lastSetMs}ms")
    }
    /** true 면 세션이 생긴 뒤 Full Space 를 요청한다(시험용 — 앱이 전체 공간 모드로 바뀐다). */
    var requestFullSpace = false

    fun onStart() { registry.currentState = Lifecycle.State.STARTED }
    fun onResume() { registry.currentState = Lifecycle.State.RESUMED }
    fun onPause() { if (registry.currentState.isAtLeast(Lifecycle.State.STARTED)) registry.currentState = Lifecycle.State.STARTED }
    fun onStop() { clear(); if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.CREATED }
    fun onDestroy() { clear(); session?.let { s -> runCatching { s.scene.spatialEnvironment.removePassthroughOpacityChangedListener(opacityListener) } }; if (registry.currentState != Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.DESTROYED; scope.cancel() }

    /** 세션을 미리 만든다(첫 투명화 때 지연이 없게). */
    fun prepare() {
        if (session != null || creating || failed) return
        creating = true
        if (registry.currentState == Lifecycle.State.INITIALIZED) registry.currentState = Lifecycle.State.CREATED
        scope.launch {
            val t0 = SystemClock.elapsedRealtime()
            val r = runCatching { Session.create(activity, kotlin.coroutines.EmptyCoroutineContext, this@XrPassthrough) }
            creating = false
            val res = r.getOrNull()
            if (res is SessionCreateSuccess) {
                session = res.session
                runCatching { res.session.scene.spatialEnvironment.addPassthroughOpacityChangedListener(opacityListener) }
                val caps = runCatching { res.session.scene.spatialCapabilities }.getOrNull()
                Log.i(TAG, "session ok in ${SystemClock.elapsedRealtime() - t0}ms caps=$caps passthroughControl=${caps?.contains(SpatialCapability.PASSTHROUGH_CONTROL)} current=${current()}")
                if (requestFullSpace) runCatching { res.session.scene.requestFullSpaceMode() }.onFailure { Log.w(TAG, "fullspace fail $it") }
            } else {
                failed = true
                Log.w(TAG, "session fail: ${res ?: r.exceptionOrNull()}")
            }
        }
    }

    private fun current(): Float? = runCatching { session?.scene?.spatialEnvironment?.currentPassthroughOpacity }.getOrNull()

    /** level 0..1(자동 투명화 진행도). 0 이면 앱 선호를 지워 시스템 기본으로. 0.05 단위로만 바꾼다. */
    fun onLevel(level: Float) {
        val s = session ?: run { prepare(); return }
        val pref = if (level < 0.02f) SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE else Math.round(level * 20f) / 20f
        if (pref == lastPref) return
        lastPref = pref
        val now = SystemClock.elapsedRealtime()
        lastSetMs = now
        val r = runCatching { s.scene.spatialEnvironment.preferredPassthroughOpacity = pref }
        if (now - lastLogMs >= 150 || level < 0.02f || level >= 0.99f) {
            lastLogMs = now
            Log.i(TAG, "t=$now level=%.2f pref=$pref ok=${r.isSuccess} current=${current()} caps=${runCatching { s.scene.spatialCapabilities }.getOrNull()}".format(level))
        }
    }

    private fun clear() {
        val s = session ?: return
        runCatching { s.scene.spatialEnvironment.preferredPassthroughOpacity = SpatialEnvironment.NO_PASSTHROUGH_OPACITY_PREFERENCE }
        lastPref = Float.NaN
    }

    companion object { const val TAG = "RideDotsPassthrough" }
}
