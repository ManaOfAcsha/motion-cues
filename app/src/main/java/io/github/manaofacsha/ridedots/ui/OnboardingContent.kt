package io.github.manaofacsha.ridedots.ui

import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.manaofacsha.ridedots.R

/** 온보딩 단계별 글·그림(순수 함수)과 그리기. 액티비티와 화면 캡처 테스트가 같이 쓴다. */
object OnboardingContent {
    enum class Step { INTRO, OVERLAY, NOTIF, BATTERY, TILE }

    data class Ui(
        val ill: Int, val title: String, val body: String,
        val primary: String, val secondary: String?,
        val result: String?, val resultOk: Boolean,
    )

    fun of(
        step: Step, overlayOk: Boolean, notifOk: Boolean, batteryOk: Boolean, tried: Boolean,
        notifPermanentlyDenied: Boolean, tileResult: Boolean?, sdk: Int,
    ): Ui = when (step) {
        Step.INTRO -> Ui(R.drawable.ill_dots, "점이 차의 움직임을 보여 줘요",
            "차가 출발·멈춤·회전하면 화면 양옆 점이 따라 움직여요. 눈과 몸이 느끼는 움직임을 맞춰 멀미를 덜 느끼게 돕는 연구용 앱이에요.\n\n운전하는 사람은 쓰지 마세요.",
            "다음", null, null, true)
        Step.OVERLAY -> {
            val ok = overlayOk
            Ui(R.drawable.ill_overlay, "'다른 앱 위에 표시'를 켜 주세요",
                "유튜브·웹툰을 보는 동안에도 점을 보여 주려면 필요해요. 점은 터치를 막지 않아요.\n\n1. 아래 '설정 열기'를 누르세요.\n2. 목록에서 RideDots 를 찾아 스위치를 켜세요.\n3. 뒤로 가기로 이 화면에 돌아오세요.",
                if (ok) "다음" else if (tried) "설정 다시 열기" else "설정 열기",
                if (ok) null else "나중에 하기",
                when { ok -> "켜졌어요"; tried -> "아직 꺼져 있어요. 목록에서 RideDots → 스위치를 켠 뒤 뒤로 가기를 눌러 주세요. 나중에 홈 화면에서도 켤 수 있어요."; else -> null },
                ok)
        }
        Step.NOTIF -> {
            val ok = notifOk
            Ui(R.drawable.ill_bell, "알림을 허용해 주세요",
                "켜져 있는 동안 알림에 '정지' 버튼이 생겨 바로 끌 수 있어요. 탑승 후 설문 알림도 여기로 와요.",
                if (ok) "다음" else if (notifPermanentlyDenied) "알림 설정 열기" else "알림 허용",
                if (ok) null else "나중에 하기",
                when {
                    ok -> "허용됐어요"
                    notifPermanentlyDenied -> "괜찮아요. 홈의 '정지'나 빠른 설정 타일로도 끌 수 있어요. 원하면 '알림 설정 열기'에서 켜 주세요."
                    tried -> "괜찮아요. 홈의 '정지'나 빠른 설정 타일로도 끌 수 있어요."
                    else -> null
                }, ok)
        }
        Step.BATTERY -> {
            val ok = batteryOk
            Ui(R.drawable.ill_battery, "(선택) 배터리 제한 풀기",
                "일부 휴대폰은 화면을 보는 중에도 센서를 멈춰 점이 굳을 수 있어요.\n\n앱 정보 > 배터리 > '제한 없음'(또는 '최적화 안 함')으로 바꾸면 더 안정적이에요. 배터리를 조금 더 써요.",
                if (ok || tried) "다음" else "배터리 설정 열기",
                if (ok || tried) null else "건너뛰기",
                when { ok -> "이미 제한이 풀려 있어요"; tried -> "바꿨다면 좋아요. 안 바꿔도 대부분 잘 돼요."; else -> null },
                ok || tried)
        }
        Step.TILE -> Ui(R.drawable.ill_tile, "빠른 설정에 '멀미 점' 타일",
            "화면 위에서 아래로 쓸어 내리면 앱을 열지 않고 켜고 끌 수 있어요.",
            when (tileResult) { null -> if (sdk >= 33) "타일 추가" else "방법 보기"; else -> "시작하기" },
            if (tileResult == null) "지금은 건너뛰기" else null,
            when (tileResult) { true -> "타일이 추가됐어요"; false -> SystemActions.TILE_MANUAL_STEPS; null -> null },
            tileResult == true)
    }

    /** 반환: 제목 뷰(초점 이동용) */
    fun render(root: View, c: Ui, index: Int, n: Int): TextView {
        val ctx = root.context
        root.findViewById<TextView>(R.id.txtStep).apply {
            text = "${index + 1} / $n"
            contentDescription = "${n}단계 중 ${index + 1}단계"
        }
        val dots = root.findViewById<LinearLayout>(R.id.stepDots)
        dots.removeAllViews()
        val dp = ctx.resources.displayMetrics.density
        for (k in 0 until n) {
            dots.addView(View(ctx).apply {
                setBackgroundResource(if (k <= index) R.drawable.bd_step_on else R.drawable.bd_step_off)
                layoutParams = LinearLayout.LayoutParams((if (k == index) 28 * dp else 14 * dp).toInt(), (14 * dp).toInt()).apply {
                    marginEnd = (6 * dp).toInt()
                }
            })
        }
        root.findViewById<ImageView>(R.id.imgStep).setImageResource(c.ill)
        val title = root.findViewById<TextView>(R.id.txtTitle)
        title.text = c.title
        root.findViewById<TextView>(R.id.txtBody).text = c.body
        root.findViewById<TextView>(R.id.txtResult).apply {
            visibility = if (c.result == null) View.GONE else View.VISIBLE
            text = if (c.resultOk) "✓  ${c.result}" else c.result
            contentDescription = c.result
            setBackgroundResource(if (c.resultOk) R.drawable.bd_card_lime else R.drawable.bd_card_pink)
        }
        root.findViewById<Button>(R.id.btnPrimary).text = c.primary
        root.findViewById<Button>(R.id.btnSecondary).apply {
            visibility = if (c.secondary == null) View.GONE else View.VISIBLE
            text = c.secondary
        }
        root.findViewById<Button>(R.id.btnSkip).visibility = if (index >= n - 1) View.INVISIBLE else View.VISIBLE
        return title
    }
}
