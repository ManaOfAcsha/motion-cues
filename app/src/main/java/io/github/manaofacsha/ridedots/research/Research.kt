package io.github.manaofacsha.ridedots.research

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Handler
import android.os.Looper
import io.github.manaofacsha.ridedots.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * 연구 참여(v0.7.0) 안드로이드 쪽 진입점. 상태·대기열은 [ResearchStore], 통신 규칙은 [ResearchSync].
 * 참여(ACTIVE)·철회 중(WITHDRAWING)일 때만 통신한다. 참여하지 않은 사람에게는 아무 일도 하지 않는다.
 */
object Research {
    private val exec = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var store: ResearchStore? = null

    /**
     * 플레이스토어판(play)의 첫 출시에는 연구 참여를 넣지 않는다(회장 결정 2026-12-16, docs/PLAY_RELEASE.md).
     * BuildConfig.PLAY 는 컴파일 상수라 play 릴리스에서는 아래 `if (BuildConfig.PLAY)` 뒤의 통신·참여 코드가 R8 에서 빠진다.
     * github 판(PLAY=false)은 지금과 똑같이 동작한다. 매니페스트(src/play)에서 인터넷 권한·연구 화면·예약 작업도 뺐다.
     */

    fun store(ctx: Context): ResearchStore = store ?: synchronized(this) {
        store ?: ResearchStore(File(ctx.applicationContext.filesDir, ResearchStore.FILE_NAME)).also { store = it }
    }

    fun state(ctx: Context) = store(ctx).load()
    fun participating(ctx: Context): Boolean = !BuildConfig.PLAY && state(ctx).phase == ResearchStore.Phase.ACTIVE

    /**
     * 간편 참여(v0.14.0 회장 지시 '체크하면 참여하는 거고', v0.15.0 고지 보강).
     * 필수 항목(탑승 요약, 익명 계정 미국 보관)만 동의한다. 멀미 점수(건강 정보)와 내 정보는 법상 따로 동의가 필요해 보내지 않는다.
     * 화면에는 OnboardingContent.STUDY_BODY 와 대상(만 19세 이상, 한국 거주)을 모두 보여 준 뒤 사용자가 '참여할게요'를 누를 때만 부른다.
     * 동의 판은 [ResearchSchema.CONSENT_VER_QUICK] 으로 남긴다(전문 동의서 2판과 구분).
     */
    fun quickJoin(ctx: Context): Boolean = join(ctx, ResearchSchema.Consent(
        ride = true, health = false, profile = false, overseas = true, age19 = true, korea = true,
        version = ResearchSchema.CONSENT_VER_QUICK,
    ))

    fun join(ctx: Context, c: ResearchSchema.Consent): Boolean {
        if (BuildConfig.PLAY) return false
        val ok = store(ctx).join(c, BuildConfig.VERSION_NAME, Build.VERSION.SDK_INT.let(::androidMajor), System.currentTimeMillis())
        if (ok) syncSoon(ctx)
        return ok
    }

    /** API 수준 → 안드로이드 주 버전(대략). 기기 모델은 보내지 않는다. */
    fun androidMajor(sdk: Int): Int = when {
        sdk >= 36 -> 16; sdk == 35 -> 15; sdk == 34 -> 14; sdk == 33 -> 13; sdk >= 31 -> 12
        sdk == 30 -> 11; sdk == 29 -> 10; sdk == 28 -> 9; else -> 8
    }

    fun setProfile(ctx: Context, p: ResearchSchema.Profile) {
        if (BuildConfig.PLAY) return
        if (store(ctx).setProfile(p, System.currentTimeMillis())) syncSoon(ctx)
    }

    /** 탑승이 끝나 설문까지 정리됐을 때(설문 저장·건너뛰기·짧은 탑승). 참여 중이 아니면 아무것도 안 한다. */
    fun onRideFinished(ctx: Context, row: Map<String, String>) {
        if (!participating(ctx)) return
        if (store(ctx).enqueueRide(row, BuildConfig.VERSION_NAME, System.currentTimeMillis())) syncSoon(ctx)
    }

    fun onSurveyDone(ctx: Context, sessionId: String) {
        if (!participating(ctx)) return
        SessionLog(ctx).rowOf(sessionId)?.let { onRideFinished(ctx, it) }
    }

    /** 연구 참여 그만두기. 즉시 수집 중단·대기열 삭제, 서버 삭제는 바로 시도하고 안 되면 연결될 때 다시. */
    fun withdraw(ctx: Context) {
        if (BuildConfig.PLAY) return
        if (store(ctx).withdraw(System.currentTimeMillis())) syncSoon(ctx) else notifyChanged()
    }

    fun setWifiOnly(ctx: Context, v: Boolean) {
        if (BuildConfig.PLAY) return
        store(ctx).setWifiOnly(v); schedule(ctx); syncSoon(ctx)
    }

    /**
     * 설문을 끝내 받지 못한 탑승도 빠짐없이(배정대로 분석): 탑승이 끝나고 24시간이 지났는데 아직 안 넣은 탑승은
     * 설문 없이 넣는다. 설문 목록(최대 20건)에서 밀려난 탑승도 여기서 잡힌다. 30일 넘은 탑승은 넣지 않는다.
     */
    fun sweep(ctx: Context, nowMs: Long = System.currentTimeMillis()) {
        val s = state(ctx)
        if (s.phase != ResearchStore.Phase.ACTIVE) return
        val pp = io.github.manaofacsha.ridedots.Prefs(ctx)
        // v0.8.0: 이모지 답을 기다리는 탑승도 설문처럼 24시간까지 기다린다.
        val pend = (pp.pendingSurveyIds + pp.pendingQuickIds).toSet()
        val seen = s.sessions.toSet()
        for (r in SessionLog(ctx).readRows()) {
            val id = r["session_id"].orEmpty()
            if (id.isEmpty() || id in seen) continue
            val start = ResearchStore.parseLocal(r["start_local"]) ?: continue
            val end = ResearchStore.parseLocal(r["end_local"]) ?: continue
            if (start < s.joinedAtMs || nowMs - start > 30L * 86_400_000L) continue
            if (id in pend && nowMs - end < 24L * 3_600_000L) continue
            store(ctx).enqueueRide(r, BuildConfig.VERSION_NAME, nowMs)
        }
    }

    /** 앱을 열 때 등: 보낼 것이 있으면 백그라운드에서 한 번 보낸다. */
    fun syncSoon(ctx: Context) {
        if (BuildConfig.PLAY) return
        val app = ctx.applicationContext
        val s = state(app)
        if (s.phase == ResearchStore.Phase.NONE) { cancel(app); notifyChanged(); return }
        exec.execute {
            if (s.phase == ResearchStore.Phase.ACTIVE) runCatching { sweep(app) }
            if (state(app).pending.isEmpty()) { cancel(app); notifyChanged(); return@execute }
            runCatching { sync(app) }
            schedule(app)
            notifyChanged()
        }
    }

    fun sync(ctx: Context): ResearchSync.Outcome =
        if (BuildConfig.PLAY) ResearchSync.Outcome.NOTHING_TO_DO else ResearchSync(store(ctx), AndroidTransport, config(ctx)).run(metered = isMetered(ctx))

    private fun notifyChanged() = main.post { listeners.forEach { runCatching { it() } } }

    // ---------------- 예약(연결되면 다시 보내기) ----------------
    private const val JOB_ID = 7302

    fun schedule(ctx: Context) {
        if (BuildConfig.PLAY) return
        runCatching {
            val js = ctx.getSystemService(JobScheduler::class.java) ?: return
            val s = state(ctx)
            if (s.phase == ResearchStore.Phase.NONE || s.pending.isEmpty()) { js.cancel(JOB_ID); return }
            val net = if (s.phase == ResearchStore.Phase.ACTIVE && s.wifiOnly) JobInfo.NETWORK_TYPE_UNMETERED else JobInfo.NETWORK_TYPE_ANY
            val job = JobInfo.Builder(JOB_ID, ComponentName(ctx, ResearchJobService::class.java))
                .setRequiredNetworkType(net)
                .setBackoffCriteria(15 * 60_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .setPersisted(true)
                .build()
            js.schedule(job)
        }
    }

    fun cancel(ctx: Context) { runCatching { ctx.getSystemService(JobScheduler::class.java)?.cancel(JOB_ID) } }

    fun isMetered(ctx: Context): Boolean = runCatching {
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }.getOrDefault(true)

    // ---------------- 통신 ----------------
    private fun config(ctx: Context) = ResearchSync.Config(
        androidPackage = ctx.packageName,
        androidCertSha1 = certSha1(ctx),
    )

    /** 앱 서명 인증서 SHA-1(대문자 16진수) — API 키의 '안드로이드 앱 제한' 확인용 머리글. 기기 식별자가 아니라 앱 배포 키 지문이다. */
    @Suppress("DEPRECATION")
    private fun certSha1(ctx: Context): String = runCatching {
        val sig = if (Build.VERSION.SDK_INT >= 28) {
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo!!.apkContentsSigners.first()
        } else {
            ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNATURES).signatures!!.first()
        }
        MessageDigest.getInstance("SHA-1").digest(sig.toByteArray()).joinToString("") { "%02X".format(it) }
    }.getOrDefault("")

    /** https + 허용된 3개 호스트만, 리다이렉트 따라가지 않음, 응답 64KB 제한. */
    object AndroidTransport : ResearchSync.Transport {
        override fun send(method: String, url: String, headers: Map<String, String>, body: String?): ResearchSync.Response {
            if (BuildConfig.PLAY) throw IOException("research disabled in play build")
            val u = URL(url)
            if (u.protocol != "https" || u.host !in ResearchSync.HOSTS) throw IOException("blocked host")
            val c = u.openConnection() as HttpURLConnection
            try {
                c.requestMethod = method
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000; c.readTimeout = 20_000
                c.useCaches = false
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                if (body != null) {
                    c.doOutput = true
                    c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                }
                val code = c.responseCode
                val stream = if (code in 200..299) c.inputStream else c.errorStream
                val text = stream?.use { s ->
                    val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
                    while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > 65_536) break }
                    out.toString("UTF-8")
                }.orEmpty()
                return ResearchSync.Response(code, text)
            } finally {
                c.disconnect()
            }
        }
    }
}

/** 연결이 생기면 대기열을 보내는 작업(JobScheduler). 보낼 것이 남으면 다시 예약된다. */
class ResearchJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Thread {
            val out = runCatching { Research.sync(this) }.getOrDefault(ResearchSync.Outcome.OFFLINE_OR_LATER)
            val left = Research.state(this).pending.isNotEmpty()
            runCatching { jobFinished(params, left && out != ResearchSync.Outcome.WAIT_WIFI) }
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
