package io.github.manaofacsha.ridedots.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.service.CueService

/**
 * 디버그 빌드 전용 adb 조작(2026-12-17 XR 시제품). 예:
 *   adb shell am broadcast -n io.github.manaofacsha.ridedots/.debug.DebugReceiver -a io.github.manaofacsha.ridedots.debug.SET --ez horizon_line true --ez see_through true
 *   adb shell am broadcast -n io.github.manaofacsha.ridedots/.debug.DebugReceiver -a io.github.manaofacsha.ridedots.debug.REPLAY --es file synthetic.csv --ez loop true
 *   adb shell am broadcast -n io.github.manaofacsha.ridedots/.debug.DebugReceiver -a io.github.manaofacsha.ridedots.debug.REPLAY --ez stop true
 */
class DebugReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = Prefs(context)
        when (intent.action) {
            ACTION_SET -> {
                if (intent.hasExtra("horizon_line")) prefs.horizonLine = intent.getBooleanExtra("horizon_line", false)
                if (intent.hasExtra("see_through")) prefs.seeThrough = intent.getBooleanExtra("see_through", false)
                if (intent.hasExtra("visibility")) prefs.visibilityAdapt = intent.getBooleanExtra("visibility", false)
                if (intent.hasExtra("onboarded")) prefs.sp.edit().putBoolean(Prefs.K_ONBOARDED, intent.getBooleanExtra("onboarded", true)).apply()
                if (intent.hasExtra("auto_hide")) prefs.autoHide = intent.getBooleanExtra("auto_hide", true)
                if (intent.hasExtra("panel")) {
                    // "w,h,dx,dy" (px, px, m, m)
                    val q = (intent.getStringExtra("panel") ?: "").split(",").map { it.trim() }
                    io.github.manaofacsha.ridedots.ui.XrPassthrough.current?.get()?.debugPanel(
                        q.getOrNull(0)?.toIntOrNull() ?: 0, q.getOrNull(1)?.toIntOrNull() ?: 0,
                        q.getOrNull(2)?.toFloatOrNull() ?: 0f, q.getOrNull(3)?.toFloatOrNull() ?: 0f)
                }
                if (intent.hasExtra("xr_fullspace")) prefs.sp.edit().putBoolean(Prefs.K_XR_FULLSPACE, intent.getBooleanExtra("xr_fullspace", false)).apply()
                Log.i(TAG, "SET horizonLine=${prefs.horizonLine} seeThrough=${prefs.seeThrough} visibility=${prefs.visibilityAdapt} autoHide=${prefs.autoHide} xrFullSpace=${prefs.sp.getBoolean(Prefs.K_XR_FULLSPACE, false)}")
            }
            ACTION_REPLAY -> {
                if (intent.getBooleanExtra("stop", false)) { SensorReplay.stop(); Log.i(TAG, "REPLAY stop"); return }
                val svc = CueService.debugInstance
                if (svc == null || !CueService.running) { Log.w(TAG, "REPLAY: 점 표시가 꺼져 있음 — 먼저 켜세요"); return }
                val file = intent.getStringExtra("file") ?: "synthetic.csv"
                SensorReplay.start(context, svc, "replay/$file", intent.getBooleanExtra("loop", false))
            }
        }
    }

    companion object {
        const val TAG = "RideDotsDebug"
        const val ACTION_SET = "io.github.manaofacsha.ridedots.debug.SET"
        const val ACTION_REPLAY = "io.github.manaofacsha.ridedots.debug.REPLAY"
    }
}
