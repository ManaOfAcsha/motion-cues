package io.github.manaofacsha.ridedots.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import io.github.manaofacsha.ridedots.ui.MainActivity

/** 빠른 설정 타일: 누르면 켜짐/꺼짐. 권한이 없으면 앱 화면을 연다. */
class CueTileService : TileService() {
    private val refresh: () -> Unit = { update() }

    override fun onStartListening() {
        CueService.listeners += refresh
        update()
    }

    override fun onStopListening() {
        CueService.listeners -= refresh
    }

    override fun onClick() {
        // 잠금화면에서는 잠금을 푼 뒤에만 동작(남이 켜고 끄거나 연구 기록이 오염되지 않게).
        if (isLocked) unlockAndRun { handleClick() } else handleClick()
    }

    private fun handleClick() {
        if (CueService.running) {
            CueService.stop(this)
        } else if (!Settings.canDrawOverlays(this)) {
            openApp()
        } else {
            try {
                CueService.start(this)
            } catch (e: Exception) {
                // 일부 기기·버전에서 백그라운드 시작 제한에 걸리면 앱 화면으로 안내
                openApp()
            }
        }
        update()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    @Suppress("DEPRECATION")
    private fun openApp() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(
                PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE)
            )
        } else {
            startActivityAndCollapse(i)
        }
    }

    private fun update() {
        val t = qsTile ?: return
        t.state = if (CueService.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "멀미 점"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (CueService.running) "켜짐" else "꺼짐"
        t.updateTile()
    }
}
