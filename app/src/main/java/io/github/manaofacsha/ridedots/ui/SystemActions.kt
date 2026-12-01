package io.github.manaofacsha.ridedots.ui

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

    /** 앱 정보 화면(배터리 > 제한 없음). 배터리 최적화 '요청' 권한은 쓰지 않는다(정책·권한 추가 없이). */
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

    const val TILE_MANUAL_STEPS = "1. 화면 맨 위에서 아래로 두 번 쓸어 내리세요.\n2. 연필(편집) 버튼을 누르세요.\n3. '멀미 점' 타일을 위 칸으로 끌어다 놓으세요."
}
