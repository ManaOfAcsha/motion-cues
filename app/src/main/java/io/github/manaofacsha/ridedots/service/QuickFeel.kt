package io.github.manaofacsha.ridedots.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.manaofacsha.ridedots.Prefs
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.ai.Ai
import io.github.manaofacsha.ridedots.i18n.T
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.SessionLog

/**
 * v0.8.0 설문 최소화: 탑승이 끝나면 가끔(기본 5번에 1번) 알림 하나 — 버튼 세 개 중 하나만 누르면 끝(앱이 열리지 않음).
 * 답은 기기 안 예보·맞춤 학습에 쓰고, 연구 참여자(건강 정보 동의)면 연구 요약에도 붙는다.
 */
object QuickFeel {
    const val ACTION = "io.github.manaofacsha.ridedots.QUICK_FEEL"
    const val EXTRA_ID = "ride_id"
    const val EXTRA_FEEL = "feel"
    private const val CHANNEL = "quick_feel"
    // 2026-12 고침: 예전엔 9 — CueService '폰을 조금 들어 보세요' 알림과 같은 번호라, 그 알림이 뜨면 아직 답 안 한 이 질문이 사라졌다.
    // 알림 번호는 앱 전체에서 겹치면 안 된다(NotificationIdsTest 가 지킨다).
    const val NOTIF_ID = 12
    /** 업데이트 전에 9번으로 올라가 있던 질문을 답할 때 같이 치운다(탑승 후에만 묻으므로 탑승 중 알림과는 안 겹친다). */
    const val LEGACY_NOTIF_ID = 9
    val LABELS: List<String> get() = listOf(T.r("😀 괜찮음", "😀 Fine"), T.r("😐 조금", "😐 A little"), T.r("🤢 불편", "🤢 Sick"))

    fun post(ctx: Context, rideId: String) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, T.r("탑승 후 한 번 묻기", "Quick after-ride check"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = T.r("가끔 탑승이 어땠는지 물어요. 설정에서 끌 수 있어요", "Sometimes asks how your ride went. You can turn this off in Settings")
                setShowBadge(false)
            })
        }
        val b = Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_dots)
            .setContentTitle(T.r("방금 탑승은 어땠어요?", "How was that ride?"))
            .setContentText(T.r("하나만 누르면 돼요. 안 해도 괜찮아요", "Just tap one. It's optional"))
            .setAutoCancel(true)
            .setTimeoutAfter(6 * 3_600_000L)
        LABELS.forEachIndexed { feel, label ->
            val pi = PendingIntent.getBroadcast(
                ctx, 40 + feel,
                Intent(ctx, QuickFeelReceiver::class.java).setAction(ACTION).putExtra(EXTRA_ID, rideId).putExtra(EXTRA_FEEL, feel),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            // 잠금 화면에서 남이 눌러 건강 관련 답을 남기지 않게(안드로이드 12+ 는 잠금 해제 후 동작)
            b.addAction(Notification.Action.Builder(null, label, pi).apply {
                if (android.os.Build.VERSION.SDK_INT >= 31) setAuthenticationRequired(true)
            }.build())
        }
        runCatching { nm.notify(NOTIF_ID, b.build()) }
    }

    /** 답 하나 기록(수신기·테스트 화면 공용) */
    fun record(ctx: Context, rideId: String, feel: Int) {
        if (feel !in 0..2 || rideId.isEmpty()) return
        Ai.store(ctx).setQuick(rideId, feel)
        Ai.invalidate()
        SessionLog(ctx).fillQuick(rideId, feel)
        val prefs = Prefs(ctx)
        if (rideId in prefs.pendingQuickIds) {
            prefs.pendingQuickIds = prefs.pendingQuickIds - rideId
            Research.onSurveyDone(ctx, rideId)
        }
    }
}

class QuickFeelReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action != QuickFeel.ACTION) return
        val id = i.getStringExtra(QuickFeel.EXTRA_ID).orEmpty()
        val feel = i.getIntExtra(QuickFeel.EXTRA_FEEL, -1)
        val pending = goAsync()
        Thread {
            runCatching { QuickFeel.record(ctx, id, feel) }
            runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(QuickFeel.NOTIF_ID) }
            runCatching { ctx.getSystemService(NotificationManager::class.java)?.cancel(QuickFeel.LEGACY_NOTIF_ID) }
            pending.finish()
        }.start()
    }
}
