package io.github.manaofacsha.ridedots.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.manaofacsha.ridedots.BuildConfig
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.service.CueService
import io.github.manaofacsha.ridedots.ui.MainActivity
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * 자동 업데이트: 확인 → 받기 → 검증(sha256·패키지명·버전·서명) → 설치(또는 미루고 알림).
 *
 * 통신은 오직 [UpdateCore.LATEST_JSON_URL] 과 그 안의 APK 주소(이 저장소 릴리스)뿐이다.
 * 어떤 단계에서 실패해도 예외를 밖으로 던지지 않는다(앱이 죽지 않게).
 */
object Updater {
    private const val SP = "ridedots_update"
    const val K_AUTO = "auto_update"
    const val K_WIFI_ONLY = "wifi_only"
    private const val K_LAST_CHECK = "last_check_ms"
    private const val K_BUCKET = "rollout_bucket"
    private const val K_READY_CODE = "ready_code"
    private const val K_READY_NAME = "ready_name"
    private const val K_READY_SHA = "ready_sha"
    private const val K_READY_CHANGES = "ready_changes"
    private const val K_BAD = "bad_key"
    private const val K_INSTALL_FAILS = "install_fails"
    private const val K_STATUS = "status"
    private const val K_LATEST_NAME = "latest_name"

    private const val JOB_ID = 7301
    private const val CHANNEL_ID = "updates"
    const val NOTIF_ID = 20
    private const val OPEN_CHECK_MIN_INTERVAL_MS = 30 * 60 * 1000L
    private const val MAX_AUTO_INSTALL_FAILS = 3

    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    /** 화면에 상태를 다시 그리도록 알리는 콜백(메인 스레드). */
    val listeners = mutableSetOf<() -> Unit>()

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(SP, Context.MODE_PRIVATE)

    fun isAuto(ctx: Context) = sp(ctx).getBoolean(K_AUTO, true)
    fun isWifiOnly(ctx: Context) = sp(ctx).getBoolean(K_WIFI_ONLY, true)
    fun status(ctx: Context): String = sp(ctx).getString(K_STATUS, null) ?: ""

    fun setAuto(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean(K_AUTO, on).apply()
        if (on) schedule(ctx, force = true) else cancel(ctx)
    }

    fun setWifiOnly(ctx: Context, on: Boolean) {
        sp(ctx).edit().putBoolean(K_WIFI_ONLY, on).apply()
        if (isAuto(ctx)) schedule(ctx, force = true)
    }

    /** 받아서 검증까지 끝난 업데이트(없으면 null). */
    data class Ready(val code: Int, val name: String, val changes: List<String>, val file: File)

    fun ready(ctx: Context): Ready? {
        val s = sp(ctx)
        val code = s.getInt(K_READY_CODE, 0)
        if (code <= BuildConfig.VERSION_CODE) return null
        val f = apkFile(ctx, code)
        if (!f.isFile) return null
        return Ready(
            code, s.getString(K_READY_NAME, "") ?: "",
            (s.getString(K_READY_CHANGES, "") ?: "").split('\n').filter { it.isNotBlank() }, f,
        )
    }

    private fun dir(ctx: Context) = File(ctx.noBackupFilesDir, "updates").apply { mkdirs() }
    private fun apkFile(ctx: Context, code: Int) = File(dir(ctx), "ridedots-$code.apk")

    // ---------------------------------------------------------------- 예약(하루 1회)

    /** 하루 1회 확인 예약. 이미 같은 조건으로 예약돼 있으면 그대로 둔다. */
    fun schedule(ctx: Context, force: Boolean = false) {
        runCatching {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            if (!isAuto(ctx)) { js.cancel(JOB_ID); return }
            val net = if (isWifiOnly(ctx)) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            val existing = js.getPendingJob(JOB_ID)
            if (!force && existing != null && existing.networkType == net) return
            val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, UpdateJobService::class.java))
                .setRequiredNetworkType(net)
                .setPeriodic(24L * 60 * 60 * 1000, 6L * 60 * 60 * 1000)
                .setRequiresBatteryNotLow(true)
                .setPersisted(true)
                .build()
            js.schedule(job)
        }
    }

    fun cancel(ctx: Context) {
        runCatching { ctx.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID) }
    }

    // ---------------------------------------------------------------- 확인·받기

    enum class Trigger { APP_OPEN, JOB, MANUAL }

    /** 비동기 확인. [done] 은 작업 스레드에서 불린다. */
    fun checkAsync(ctx: Context, trigger: Trigger, done: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        if (trigger != Trigger.MANUAL) {
            if (!isAuto(app)) { done?.invoke(); return }
            if (trigger == Trigger.APP_OPEN &&
                System.currentTimeMillis() - sp(app).getLong(K_LAST_CHECK, 0) < OPEN_CHECK_MIN_INTERVAL_MS
            ) { done?.invoke(); return }
        }
        executor.execute {
            try {
                checkNow(app, trigger)
            } catch (t: Throwable) {
                setStatus(app, T.r("확인하지 못했어요. 잠시 뒤에 다시 해요(${t.javaClass.simpleName})", "Couldn't check. Will retry soon (${t.javaClass.simpleName})"))
            } finally {
                done?.invoke()
            }
        }
    }

    private fun checkNow(ctx: Context, trigger: Trigger) {
        cleanupOld(ctx)
        if (isWifiOnly(ctx) && trigger != Trigger.MANUAL && isMetered(ctx)) {
            setStatus(ctx, T.r("와이파이에 연결되면 확인해요", "Will check on Wi-Fi"))
            return
        }
        setStatus(ctx, T.r("확인 중", "Checking"))
        // 시도 시각을 먼저 기록: 오프라인일 때 화면을 열 때마다 다시 접속하지 않게(v0.2.2).
        sp(ctx).edit().putLong(K_LAST_CHECK, System.currentTimeMillis()).apply()
        val json = httpGet(UpdateCore.LATEST_JSON_URL, UpdateCore.MAX_JSON_BYTES.toLong(), null)
        val info = UpdateCore.parse(String(json, Charsets.UTF_8))
        sp(ctx).edit().putLong(K_LAST_CHECK, System.currentTimeMillis())
            .putString(K_LATEST_NAME, info.versionName).apply()
        val s = sp(ctx)
        when (UpdateCore.decide(
            info, BuildConfig.VERSION_CODE, Build.VERSION.SDK_INT,
            s.getInt(K_READY_CODE, 0).takeIf { apkFile(ctx, it).isFile } ?: 0,
            // 직접 '확인'을 누르면 예전 검증 실패 기록을 무시하고 한 번 더 받아 본다(일시적 실패로 영구 차단되지 않게).
            s.getString(K_READY_SHA, null), if (trigger == Trigger.MANUAL) null else s.getString(K_BAD, null),
            bucket = bucket(ctx), manual = trigger == Trigger.MANUAL,
        )) {
            UpdateCore.Decision.HELD -> { setStatus(ctx, T.r("${info.versionName}: 배포를 잠시 멈췄어요", "${info.versionName}: rollout paused")); return }
            UpdateCore.Decision.NOT_YET -> { setStatus(ctx, T.r("${info.versionName}: 차례대로 배포하는 중이에요", "${info.versionName}: rolling out gradually")); return }
            UpdateCore.Decision.NONE -> { setStatus(ctx, T.r("최신 버전이에요(${BuildConfig.VERSION_NAME})", "Up to date (${BuildConfig.VERSION_NAME})")); return }
            UpdateCore.Decision.TOO_NEW_ANDROID -> {
                setStatus(ctx, T.r("${info.versionName}: 이 폰에서는 쓸 수 없어요", "${info.versionName}: not available for this phone")); return
            }
            UpdateCore.Decision.KNOWN_BAD -> {
                setStatus(ctx, T.r("${info.versionName}: 파일 검증에 실패해서 받지 않았어요", "${info.versionName}: file check failed, not downloaded")); return
            }
            UpdateCore.Decision.ALREADY_READY -> Unit
            UpdateCore.Decision.DOWNLOAD -> {
                if (!download(ctx, info)) return
            }
        }
        onReady(ctx, trigger)
    }

    private fun download(ctx: Context, info: UpdateInfo): Boolean {
        setStatus(ctx, T.r("${info.versionName} 받는 중", "Downloading ${info.versionName}"))
        val target = apkFile(ctx, info.versionCode)
        val tmp = File(dir(ctx), "download.tmp")
        tmp.delete()
        httpGet(info.apkUrl, UpdateCore.MAX_APK_BYTES, tmp)
        val problem = verify(ctx, tmp, info)
        if (problem != null) {
            tmp.delete()
            sp(ctx).edit().putString(K_BAD, UpdateCore.key(info)).apply()
            setStatus(ctx, T.r("안전 검사에 실패해서 지웠어요: $problem", "Deleted after failing the safety check: $problem"))
            return false
        }
        target.delete()
        if (!tmp.renameTo(target)) throw IOException("rename failed")
        sp(ctx).edit()
            .putInt(K_READY_CODE, info.versionCode).putString(K_READY_NAME, info.versionName)
            .putString(K_READY_SHA, info.sha256).putString(K_READY_CHANGES, info.changes.joinToString("\n"))
            .putInt(K_INSTALL_FAILS, 0)
            .apply()
        return true
    }

    /** 검증 실패 이유(쉬운 말) 또는 null(통과). */
    private fun verify(ctx: Context, f: File, info: UpdateInfo): String? {
        if (!UpdateCore.verifySha256(f, info.sha256)) return T.r("파일 지문(sha256)이 달라요", "File fingerprint (sha256) doesn't match")
        val pm = ctx.packageManager
        val archive = archiveInfo(pm, f) ?: return T.r("APK를 읽을 수 없어요", "Can't read the APK")
        if (archive.packageName != ctx.packageName) return T.r("다른 앱의 파일이에요", "The file belongs to a different app")
        @Suppress("DEPRECATION")
        val code = if (Build.VERSION.SDK_INT >= 28) archive.longVersionCode else archive.versionCode.toLong()
        if (code != info.versionCode.toLong()) return T.r("버전 번호가 안내와 달라요", "Version number doesn't match the release info")
        if (code <= BuildConfig.VERSION_CODE) return T.r("지금 버전보다 새 버전이 아니에요", "Not newer than the current version")
        val mine = pm.getPackageInfo(ctx.packageName, signFlags())
        if (!UpdateCore.sameSigners(signerHashes(mine), signerHashes(archive))) return T.r("서명이 지금 앱과 달라요", "Signature doesn't match this app")
        return null
    }

    @Suppress("DEPRECATION")
    private fun signFlags() =
        if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES

    @Suppress("DEPRECATION")
    private fun archiveInfo(pm: PackageManager, f: File): PackageInfo? = runCatching {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(f.path, PackageManager.PackageInfoFlags.of(signFlags().toLong()))
        } else {
            pm.getPackageArchiveInfo(f.path, signFlags())
        }
    }.getOrNull()

    @Suppress("DEPRECATION")
    private fun signerHashes(pi: PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            pi.signingInfo?.apkContentsSigners
        } else {
            pi.signatures
        } ?: return emptySet()
        return sigs.map { UpdateCore.sha256Hex(it.toByteArray()) }.toSet()
    }

    private fun isMetered(ctx: Context): Boolean = runCatching {
        ctx.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: true
    }.getOrDefault(true)

    /**
     * GET. 허용 주소만, https 만, 크기 제한. [out] 이 있으면 파일로, 없으면 바이트로 돌려준다.
     * 리다이렉트는 직접 따라가며 매번 주소를 검사한다.
     */
    private fun httpGet(start: String, maxBytes: Long, out: File?): ByteArray {
        var url = URL(start)
        repeat(5) {
            if (!UpdateCore.isAllowedFinalUrl(url.protocol, url.host)) throw IOException("blocked host")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = 30_000
                c.useCaches = false
                c.setRequestProperty("User-Agent", "RideDots-updater")
                c.setRequestProperty("Accept-Encoding", "identity")
                val code = c.responseCode
                if (code in 300..399) {
                    val loc = c.getHeaderField("Location") ?: throw IOException("redirect without location")
                    url = URL(url, loc)
                    return@repeat
                }
                if (code != 200) throw IOException("HTTP $code")
                val len = c.contentLengthLong
                if (len > maxBytes) throw IOException("too large")
                c.inputStream.use { input ->
                    val buf = ByteArray(64 * 1024)
                    var total = 0L
                    val sink = out?.outputStream() ?: java.io.ByteArrayOutputStream()
                    sink.use { o ->
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > maxBytes) throw IOException("too large")
                            o.write(buf, 0, n)
                        }
                    }
                    return if (sink is java.io.ByteArrayOutputStream) sink.toByteArray() else ByteArray(0)
                }
            } finally {
                c.disconnect()
            }
        }
        throw IOException("too many redirects")
    }

    /** 이미 설치된 버전 이하의 받은 파일은 지운다(업데이트가 끝난 뒤 정리). */
    fun cleanupOld(ctx: Context) {
        runCatching {
            val readyCode = sp(ctx).getInt(K_READY_CODE, 0)
            dir(ctx).listFiles()?.forEach { f ->
                val code = Regex("ridedots-(\\d+)\\.apk").matchEntire(f.name)?.groupValues?.get(1)?.toIntOrNull()
                if (f.name == "download.tmp" && System.currentTimeMillis() - f.lastModified() > 3_600_000) f.delete()
                if (code != null && (code <= BuildConfig.VERSION_CODE || code != readyCode)) f.delete()
            }
            if (readyCode in 1..BuildConfig.VERSION_CODE) {
                sp(ctx).edit().remove(K_READY_CODE).remove(K_READY_SHA).remove(K_READY_NAME)
                    .remove(K_READY_CHANGES).remove(K_INSTALL_FAILS).apply()
            }
        }
    }

    // ---------------------------------------------------------------- 설치 시점 결정

    /**
     * 받은 업데이트가 준비됐을 때.
     * - 점 표시 중: 설치를 미루고 "업데이트 준비됨 — 누르면 설치" 알림.
     * - 앱 화면이 열려 있음: 화면에 '지금 설치' 버튼을 보여 준다(쓰는 중에 앱이 갑자기 꺼지지 않게).
     * - 그 밖(하루 1회 백그라운드 확인): 바로 설치 시도.
     */
    /** 설치마다 고정된 0~99 번호(단계 배포용). 처음 한 번 무작위로 정해 저장한다. 기기 식별자는 쓰지 않는다. */
    fun bucket(ctx: Context): Int {
        val s = sp(ctx)
        val b = s.getInt(K_BUCKET, -1)
        if (b in 0..99) return b
        val n = kotlin.random.Random.nextInt(100)
        s.edit().putInt(K_BUCKET, n).apply()
        return n
    }

    fun onReady(ctx: Context, trigger: Trigger) {
        val r = ready(ctx) ?: return
        setStatus(ctx, T.r("새 버전(${r.name})이 준비됐어요", "New version ${r.name} is ready"))
        when {
            CueService.running -> postReadyNotification(ctx, r, deferred = true)
            trigger == Trigger.JOB && !MainActivity.visible && !io.github.manaofacsha.ridedots.ui.SurveyActivity.visible -> {
                if (sp(ctx).getInt(K_INSTALL_FAILS, 0) >= MAX_AUTO_INSTALL_FAILS) postReadyNotification(ctx, r, false)
                else UpdateInstaller.install(ctx, r)
            }
            MainActivity.visible -> Unit // 화면의 '지금 설치' 버튼
            else -> postReadyNotification(ctx, r, deferred = false)
        }
    }

    /** 점 표시를 멈췄을 때: 미뤄 둔 업데이트가 있으면 알림으로 알려 준다(정지 직후 앱이 갑자기 꺼지지 않게). */
    fun onCueStopped(ctx: Context) {
        if (UpdateInstaller.installing) return
        runCatching { ready(ctx)?.let { postReadyNotification(ctx, it, deferred = false) } }
    }

    fun recordInstallFailure(ctx: Context, msg: String) {
        val s = sp(ctx)
        s.edit().putInt(K_INSTALL_FAILS, s.getInt(K_INSTALL_FAILS, 0) + 1).apply()
        setStatus(ctx, msg)
    }

    fun setStatus(ctx: Context, msg: String) {
        sp(ctx).edit().putString(K_STATUS, msg).apply()
        main.post { listeners.toList().forEach { runCatching { it() } } }
    }

    // ---------------------------------------------------------------- 알림

    fun ensureChannel(ctx: Context): NotificationManager {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, T.r("앱 업데이트", "App updates"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = T.r("새 버전 준비와 설치 확인", "New version ready and install prompts")
                    setShowBadge(false)
                }
            )
        }
        return nm
    }

    fun postReadyNotification(ctx: Context, r: Ready, deferred: Boolean) {
        val tap = PendingIntent.getBroadcast(
            ctx, 20, Intent(ctx, UpdateReceiver::class.java).setAction(UpdateReceiver.ACTION_INSTALL_NOW),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val text = (if (deferred) T.r("내린 뒤에 누르면 설치해요", "Tap to install after your ride") else T.r("누르면 설치해요", "Tap to install")) +
            if (r.changes.isNotEmpty()) "\n" + r.changes.take(2).joinToString("\n") { "• $it" } else ""
        post(ctx, T.r("새 버전 ${r.name}", "New version ${r.name}"), text, tap)
    }

    fun post(ctx: Context, title: String, text: String, tap: PendingIntent) {
        runCatching {
            val nm = ensureChannel(ctx)
            val n = Notification.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_dots)
                .setContentTitle(title)
                .setContentText(text.lineSequence().first())
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .build()
            nm.notify(NOTIF_ID, n)
        }
    }

    fun cancelNotification(ctx: Context) {
        runCatching { ctx.getSystemService(NotificationManager::class.java).cancel(NOTIF_ID) }
    }

    /** 앱 첫 화면을 여는 PendingIntent. */
    fun openAppIntent(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 21, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
