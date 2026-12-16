package io.github.manaofacsha.ridedots.ui

import android.content.Context

/**
 * 2026-12-17 XR 시제품: 안드로이드 XR 기기(헤드셋·안경)인지 알아낸다.
 * 기능 이름은 XR 에뮬레이터(android-34 google-xr)의 `pm list features` 로 확인함:
 * `android.software.xr.api.spatial=1`, `android.software.xr.api.openxr` (Jetpack XR 문서의 FEATURE_XR_API_SPATIAL 과 같은 값).
 * 일반 폰·태블릿에는 이 기능이 없으므로 폰 동작은 그대로다.
 */
object Xr {
    const val FEATURE_SPATIAL = "android.software.xr.api.spatial"

    fun isXr(ctx: Context): Boolean = runCatching { ctx.packageManager.hasSystemFeature(FEATURE_SPATIAL) }.getOrDefault(false)
}
