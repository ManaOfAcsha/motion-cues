package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.Manifest
import android.app.Activity
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.service.CueTileService

/** 시스템 설정 화면 열기·권한 확인 모음(온보딩과 메인 화면이 같이 쓴다). 실패해도 앱이 꺼지지 않게 runCatching. */
object SystemActions {
    fun hasOverlay(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun notifGranted(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun ignoringBattery(ctx: Context): Boolean =
        runCatching { ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName) }.getOrDefault(false)

    fun openOverlay(a: Activity) = runCatching {
        a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${a.packageName}")))
    }.recoverCatching { a.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)) }.isSuccess

    fun openNotifSettings(a: Activity) = runCatching {
        a.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, a.packageName))
    }.recoverCatching { openAppDetails(a) }.isSuccess

    /**
     * 백그라운드 실행(배터리 최적화 제외) 허용 — 시스템 '허용/거부' 창을 바로 띄운다(한 번 누르면 끝).
     * REQUEST_IGNORE_BATTERY_OPTIMIZATIONS 권한이 필요하다(사이드로드 배포라 Play 정책 무관, README 참고).
     * 일부 제조사는 이 창을 막아 두므로 실패하면 → 배터리 최적화 목록 → 앱 정보 화면 순서로 물러선다.
     * 이미 허용돼 있으면 앱 정보 화면(배터리 항목 확인용)을 연다.
     */
    fun requestIgnoreBattery(a: Activity): Boolean {
        if (ignoringBattery(a)) return openAppDetails(a)
        // v0.15.0 플레이스토어판은 '허용' 창을 바로 띄우는 권한이 없다 → 배터리 최적화 목록으로 안내
        if (io.github.manaofacsha.ridedots.BuildConfig.PLAY) return runCatching {
            a.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.isSuccess || openAppDetails(a)
        return runCatching {
            a.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${a.packageName}")))
        }.recoverCatching {
            a.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }.isSuccess || openAppDetails(a)
    }

    /** 삼성(One UI)은 '배터리 > 백그라운드 사용 제한(절전 예외 앱·사용하지 않는 앱 절전)'이 따로 있다. */
    fun isSamsung(): Boolean = Build.MANUFACTURER.equals("samsung", ignoreCase = true)

    /**
     * 삼성 '디바이스 케어 > 배터리' 화면을 연다 [기기·One UI 버전마다 다를 수 있음 → 추정 경로].
     * 없으면 앱 정보 화면으로 물러선다.
     */
    fun openSamsungBattery(a: Activity): Boolean {
        val candidates = listOf(
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity"),
            ComponentName("com.samsung.android.sm", "com.samsung.android.sm.battery.ui.BatteryActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity"),
        )
        for (c in candidates) {
            if (runCatching { a.startActivity(Intent().setComponent(c)) }.isSuccess) return true
        }
        return openAppDetails(a)
    }

    /** v0.10.0 짧게: 한 경로만(설정 카드 ⓘ·온보딩). 다른 길('사용하지 않는 앱 절전' 끄기)은 [SAMSUNG_STEPS_MORE]. */
    val SAMSUNG_STEPS: String get() = T.r("삼성: 배터리 > 백그라운드 사용 제한 > '절전 예외 앱'에 RideDots 추가",
        "Samsung: Battery > Background usage limits > add RideDots to 'Never sleeping apps'")
    val SAMSUNG_STEPS_MORE: String get() = T.r("삼성 폰은 한 가지 더 해 주세요. 설정 > 배터리 > 백그라운드 사용 제한에서 '사용하지 않는 앱을 절전 상태로 전환'을 끄거나, '절전 예외 앱'에 RideDots를 추가하세요.",
        "On Samsung phones, one more step: in Settings > Battery > Background usage limits, turn off 'Put unused apps to sleep' or add RideDots to 'Never sleeping apps'.")

    /** 앱 정보 화면(배터리 > 제한 없음). 허용 창이 안 뜨는 기기의 마지막 길. */
    fun openAppDetails(a: Activity) = runCatching {
        a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.packageName}")))
    }.isSuccess

    fun openUrl(a: Activity, url: String) = runCatching {
        a.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.isSuccess

    /**
     * 빠른 설정 타일 추가. 안드로이드 13+ 은 시스템 추가 창, 그 아래는 false(손으로 추가 안내).
     * 결과: true=추가됨/이미 있음, false=거절·지원 안 함·오류 → 호출한 쪽이 손 안내를 보여 준다.
     */
    fun requestAddTile(a: Activity, done: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) { done(false); return }
        runCatching {
            a.getSystemService(StatusBarManager::class.java).requestAddTileService(
                ComponentName(a, CueTileService::class.java),
                a.getString(R.string.tile_label),
                Icon.createWithResource(a, R.drawable.ic_tile),
                a.mainExecutor,
            ) { result ->
                done(result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                    result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED)
            }
        }.onFailure { done(false) }
    }

    val TILE_MANUAL_STEPS: String get() = T.r("① 위에서 두 번 쓸어내리기\n② 연필(편집) 누르기\n③ 'RideDots'를 위 칸으로 끌기",
        "① Swipe down twice from the top\n② Tap the pencil (Edit)\n③ Drag 'RideDots' up into the active tiles")
}
