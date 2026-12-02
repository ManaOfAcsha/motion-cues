package io.github.manaofacsha.ridedots.service

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import io.github.manaofacsha.ridedots.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v0.15.0 실기기 고장 흔적 남기기(검토 지적: 실제 폰에서 고장 나도 알 방법이 없었다).
 *
 * 1. 앱이 오류로 꺼지면 오류 내용과 직전 진단 기록을 [CRASH_FILE] 에 남긴다.
 * 2. 켜져 있는 동안 1분마다 진단 기록 끝부분을 [TAIL_FILE] 에 저장한다. 시스템이 앱을 강제로 끄면 메모리 기록은 사라지기 때문이다.
 * 3. 안드로이드 11 이상에서는 시스템이 기억하는 '최근에 꺼진 이유'(메모리 부족, 사용자 강제 종료, 오류 등)를 읽는다.
 * 셋 다 이 폰 안에만 있고, 진단 화면의 '기록 보내기'를 눌렀을 때 사용자가 고른 앱으로만 나간다.
 */
object CrashKeeper {
    private const val CRASH_FILE = "crash_log.txt"
    private const val TAIL_FILE = "diag_tail.txt"
    private const val MAX_BYTES = 24_000
    @Volatile private var installed = false

    fun install(ctx: Context) {
        if (installed) return
        installed = true
        val app = ctx.applicationContext
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                val tail = CueDiagnostics.log.format(SystemClock.elapsedRealtime()).lines().takeLast(40).joinToString("\n")
                append(File(app.filesDir, CRASH_FILE), "=== ${stamp()} v${BuildConfig.VERSION_NAME} 오류로 꺼짐 (스레드 ${t.name})\n$sw\n--- 직전 기록\n$tail\n")
            }
            prev?.uncaughtException(t, e)
        }
    }

    /** 켜진 동안 1분마다(서비스): 진단 기록 끝 200줄을 파일로 */
    fun saveTail(ctx: Context) {
        runCatching {
            val text = CueDiagnostics.log.format(SystemClock.elapsedRealtime()).lines().takeLast(200).joinToString("\n")
            File(ctx.filesDir, TAIL_FILE).writeText("저장 ${stamp()} v${BuildConfig.VERSION_NAME}\n$text\n")
        }
    }

    /** '기록 보내기'에 붙일 글: 꺼진 이유, 오류 기록, 마지막으로 저장된 진단 기록 */
    fun report(ctx: Context): String = buildString {
        append("--- 최근에 앱이 꺼진 이유(시스템 기록) ---\n").append(exitReasons(ctx).ifEmpty { "(없음 또는 안드로이드 10 이하)" }).append("\n\n")
        append("--- 오류로 꺼진 기록 ---\n").append(read(File(ctx.filesDir, CRASH_FILE)).ifEmpty { "(없음)" }).append("\n\n")
        append("--- 마지막으로 저장된 진단 기록 ---\n").append(read(File(ctx.filesDir, TAIL_FILE)).ifEmpty { "(없음)" })
    }

    fun exitReasons(ctx: Context): String {
        if (Build.VERSION.SDK_INT < 30) return ""
        return runCatching {
            val am = ctx.getSystemService(ActivityManager::class.java)
            am.getHistoricalProcessExitReasons(ctx.packageName, 0, 6).joinToString("\n") { i ->
                "${SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(Date(i.timestamp))} ${reasonName(i.reason)}" +
                    (i.description?.let { ", $it" } ?: "") + ", 중요도 ${i.importance}"
            }
        }.getOrDefault("")
    }

    private fun reasonName(r: Int): String = when (r) {
        ApplicationExitInfo.REASON_ANR -> "응답 없음(ANR)"
        ApplicationExitInfo.REASON_CRASH -> "오류(CRASH)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "오류(NATIVE)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "메모리 부족"
        ApplicationExitInfo.REASON_USER_REQUESTED -> "사용자가 강제 종료"
        ApplicationExitInfo.REASON_USER_STOPPED -> "사용자가 앱 중지"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "자원 과다 사용"
        ApplicationExitInfo.REASON_SIGNALED -> "시스템 신호(절전 등)"
        ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "권한 바뀜"
        ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "의존 프로세스 종료"
        ApplicationExitInfo.REASON_EXIT_SELF -> "앱이 스스로 종료"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "시작 실패"
        else -> "기타($r)"
    }

    private fun stamp() = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
    private fun read(f: File) = runCatching { if (f.exists()) f.readText() else "" }.getOrDefault("")
    private fun append(f: File, s: String) {
        val all = read(f) + s
        f.writeText(if (all.length > MAX_BYTES) all.takeLast(MAX_BYTES) else all)
    }
}
