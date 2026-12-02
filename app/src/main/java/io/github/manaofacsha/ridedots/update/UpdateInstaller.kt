package io.github.manaofacsha.ridedots.update

import android.app.PendingIntent
import android.app.job.JobParameters
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.service.CueService
import io.github.manaofacsha.ridedots.ui.MainActivity

/**
 * PackageInstaller 세션으로 설치한다.
 *
 * 안드로이드 12(API 31)+ 에서는 setRequireUserAction(USER_ACTION_NOT_REQUIRED) 로 '확인 창 없이' 설치를 요청한다.
 * 공식 문서 기준으로 확인 창이 생략되는 조건(모두 만족해야 함):
 *  1) 이 앱에 '이 출처 허용'(REQUEST_INSTALL_PACKAGES)이 켜져 있음
 *  2) 설치할 APK 의 targetSdk 가 기기 버전에 따른 하한 이상
 *     (12: 29+, 13: 30+, 14: 31+, 15: 33+, 16: 34+, 17: 35+) — RideDots 는 34 라 안드로이드 17 에서는 확인 창이 뜬다
 *  3) 설치 주체가 기존 앱의 설치자이거나 '자기 자신을 업데이트'하는 경우 — RideDots 는 자기 자신을 업데이트하므로 해당
 *  4) UPDATE_PACKAGES_WITHOUT_USER_ACTION 권한 선언
 * 조건이 안 맞으면 시스템이 STATUS_PENDING_USER_ACTION 을 돌려주고, 그때는 확인 창(화면이 열려 있으면 바로, 아니면 알림)을 띄운다.
 * 안드로이드 8~11 은 항상 확인 창이 뜬다.
 */
object UpdateInstaller {
    @Volatile var installing = false
        private set

    // v0.15.0 플레이스토어판은 설치 권한이 없어 이 API 를 부르면 SecurityException(안드로이드 15 에뮬레이터에서 실행 즉시 꺼짐 재현)
    fun canInstall(ctx: Context): Boolean = BuildConfig.SELF_UPDATE && ctx.packageManager.canRequestPackageInstalls()

    fun unknownSourcesSettings(ctx: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))

    /** 어느 스레드에서 불러도 된다. 실패해도 예외를 던지지 않는다. */
    fun install(ctx: Context, r: Updater.Ready) {
        val app = ctx.applicationContext
        if (!canInstall(app)) {
            Updater.setStatus(app, T.r("새 버전(${r.name})을 설치하려면 허용이 필요해요", "Allow app installs to get version ${r.name}"))
            if (!MainActivity.visible) {
                Updater.post(
                    app, T.r("설치 허용이 필요해요", "Allow app installs"),
                    T.r("앱 설정 > '설치 허용'을 한 번만 켜 주세요", "Turn on Settings > Allow from this source once"),
                    Updater.openAppIntent(app),
                )
            }
            return
        }
        if (CueService.running) { Updater.postReadyNotification(app, r, deferred = true); return }
        installing = true
        Thread {
            try {
                doInstall(app, r)
            } catch (t: Throwable) {
                installing = false
                Updater.recordInstallFailure(app, T.r("설치하지 못했어요(${t.javaClass.simpleName}). 다음에 다시 해요", "Couldn't install (${t.javaClass.simpleName}). Will try again later"))
            }
        }.start()
    }

    private fun doInstall(ctx: Context, r: Updater.Ready) {
        val pi = ctx.packageManager.packageInstaller
        // 이전에 끝나지 않은 세션 정리
        pi.mySessions.forEach { runCatching { pi.abandonSession(it.sessionId) } }

        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(r.file.length())
            setInstallReason(PackageManager.INSTALL_REASON_USER)
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = pi.createSession(params)
        val session = pi.openSession(id)
        try {
            session.openWrite("base.apk", 0, r.file.length()).use { out ->
                r.file.inputStream().use { it.copyTo(out, 64 * 1024) }
                session.fsync(out)
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val result = PendingIntent.getBroadcast(
                ctx, id,
                Intent(ctx, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_RESULT).setPackage(ctx.packageName),
                flags,
            )
            // v0.15.0: 파일을 쓰는 사이에 점을 켰으면 설치를 미룬다(탑승 중 앱이 꺼지지 않게).
            if (CueService.running) {
                runCatching { session.abandon() }
                installing = false
                Updater.postReadyNotification(ctx, r, deferred = true)
                return
            }
            Updater.setStatus(ctx, T.r("${r.name} 설치 중이에요. 앱이 잠깐 닫혀요", "Installing ${r.name}. The app will close briefly"))
            session.commit(result.intentSender)
        } catch (t: Throwable) {
            runCatching { session.abandon() }
            throw t
        } finally {
            session.close()
        }
    }

    internal fun onResult(ctx: Context, intent: Intent) {
        installing = false
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = (if (Build.VERSION.SDK_INT >= 33)
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
                confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                val name = Updater.ready(ctx)?.name ?: ""
                Updater.setStatus(ctx, T.r("$name: 확인 창에서 '업데이트'를 눌러 주세요", "$name: tap Update in the prompt"))
                val shown = MainActivity.visible && !CueService.running && runCatching { ctx.startActivity(confirm) }.isSuccess
                if (!shown) {
                    // v0.2.2: 확인 창을 바로 여는 대신 '지금 설치' 경로로 보낸다 — 점 표시 중이면 먼저 끄고 새 세션으로 설치.
                    Updater.post(
                        ctx, T.r("설치를 확인해 주세요($name)", "Confirm install ($name)"),
                        T.r("누르면 확인 창이 열려요", "Tap to open the prompt"),
                        PendingIntent.getBroadcast(
                            ctx, 22, Intent(ctx, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_INSTALL_NOW),
                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                        ),
                    )
                }
            }
            PackageInstaller.STATUS_SUCCESS -> Updater.setStatus(ctx, T.r("업데이트 완료", "Update complete"))
            PackageInstaller.STATUS_FAILURE_ABORTED ->
                Updater.recordInstallFailure(ctx, T.r("설치를 취소했어요. '설치'를 누르면 다시 해요", "Install canceled. Tap Install to try again"))
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty().take(120)
                Updater.recordInstallFailure(ctx, T.r("설치하지 못했어요(코드 $status). 다음에 다시 해요. $msg", "Install failed (code $status). Will try again later. $msg").trim())
            }
        }
    }
}

/** 앱 내부 전용 수신기(외부 앱이 보낼 수 없음): 설치 결과, 알림의 '누르면 설치'. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        runCatching {
            when (intent.action) {
                ACTION_RESULT -> UpdateInstaller.onResult(context, intent)
                ACTION_INSTALL_NOW -> {
                    Updater.cancelNotification(context)
                    val r = Updater.ready(context) ?: return
                    if (CueService.running) {
                        // 사용자가 직접 눌렀으므로 점 표시를 끄고(기록은 저장됨) 잠시 뒤 설치한다.
                        CueService.stop(context)
                        val app = context.applicationContext
                        val pending = goAsync()
                        Handler(Looper.getMainLooper()).postDelayed({
                            try { UpdateInstaller.install(app, r) } finally { pending.finish() }
                        }, 1500)
                    } else {
                        UpdateInstaller.install(context, r)
                    }
                }
                else -> Unit
            }
        }
    }

    companion object {
        const val ACTION_RESULT = "io.github.manaofacsha.ridedots.UPDATE_RESULT"
        const val ACTION_INSTALL_NOW = "io.github.manaofacsha.ridedots.UPDATE_INSTALL_NOW"
    }
}

/** 업데이트가 끝나 새 버전이 처음 실행될 때(시스템 방송): 받은 파일 정리, 하루 1회 확인 다시 예약. */
class PackageReplacedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching {
            Updater.cancelNotification(context)
            Updater.cleanupOld(context)
            Updater.setStatus(context, T.r("업데이트 완료(${BuildConfig.VERSION_NAME})", "Updated to ${BuildConfig.VERSION_NAME}"))
            Updater.schedule(context, force = true)
        }
    }
}

/** 하루 1회 확인(JobScheduler). 네트워크 조건(와이파이만/아무 네트워크)은 예약할 때 정한다. */
class UpdateJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Updater.checkAsync(this, Updater.Trigger.JOB) { runCatching { jobFinished(params, false) } }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = false
}
