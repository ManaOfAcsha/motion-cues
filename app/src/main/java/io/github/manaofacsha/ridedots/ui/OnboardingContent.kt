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
        notifPermanentlyDenied: Boolean, tileResult: Boolean?, sdk: Int, samsung: Boolean = false,
    ): Ui = when (step) {
        Step.INTRO -> Ui(R.drawable.ill_dots, "나만의 멀미 예보 · 맞춤 완화",
            "탈수록 나를 배워 '10분 안에 불편해질 것 같아요'를 미리 알려 주고, 나에게 편한 방법(점 모양·수평선·호흡)을 찾아 줘요. 배우는 건 모두 이 폰 안에서만 해요.\n\n" +
                "화면 양옆 점은 차의 움직임을 보여 줘요(휴대폰 자체 점 기능을 쓰면 설정에서 '예보만'으로). 연구용 실험 앱이라 효과는 아직 확인 중이에요. 운전하는 사람은 쓰지 마세요.",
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
                "켜져 있는 동안 알림에 '정지' 버튼이 생겨 바로 끌 수 있어요. 멀미 예보 미리 알림도 여기로 와요.",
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
            // v0.3.1: 실제 허용 상태로 판정한다. 한 번 눌렀다고 '다음'으로 바꾸지 않는다(설정 안 했으면 계속 '설정하기').
            val ok = batteryOk
            Ui(R.drawable.ill_battery, "백그라운드 실행을 허용해 주세요",
                "다른 앱을 보는 동안 휴대폰이 RideDots 를 재우면 점이 굳어요.\n\n'설정하기'를 누르고, 뜨는 창에서 '허용'을 누르면 끝이에요. 배터리를 조금 더 써요(켜 둔 동안만)." +
                    if (samsung) "\n\n삼성 폰은 설정 탭 > 백그라운드 실행에서 '절전 예외'도 함께 켜 두면 더 좋아요." else "",
                if (ok) "다음" else if (tried) "다시 설정하기" else "설정하기",
                if (ok) null else "나중에 하기",
                when {
                    ok -> "허용됐어요. 점이 멈추지 않게 계속 돌아요."
                    tried -> "아직 허용되지 않았어요. '다시 설정하기'를 누르거나, 나중에 설정 탭 '백그라운드 실행'에서 켤 수 있어요."
                    else -> null
                }, ok)
        }
        Step.TILE -> Ui(R.drawable.ill_tile, "빠른 설정에 '멀미 점' 타일",
            "화면 위에서 아래로 쓸어 내리면 앱을 열지 않고 켜고 끌 수 있어요.\n\n이 안내는 '도움말' 탭 > '시작 안내 다시 보기'로 언제든 다시 볼 수 있어요.",
            when (tileResult) { null -> if (sdk >= 33) "타일 추가" else "방법 보기"; else -> "시작하기" },
            if (tileResult == null) "지금은 건너뛰기" else null,
            when (tileResult) { true -> "타일이 추가됐어요"; false -> SystemActions.TILE_MANUAL_STEPS; null -> null },
            tileResult == true)
    }

    /**
     * 반환: 제목 뷰(초점 이동용).
     * [onDot] 는 예전 호환용(v0.9.0 부터 진행 점은 보기만 — 누를 수 없는데 누를 수 있어 보이지 않게, 뒤로는 이전 버튼).
     */
    fun render(root: View, c: Ui, index: Int, n: Int, onDot: ((Int) -> Unit)? = null): TextView {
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
                // v0.9.0: 진행 점은 보기만(14dp 라 누르기 어렵고 버튼처럼 안 보임). 뒤로는 '이전' 버튼.
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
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
        // 이전: 첫 단계에선 숨김. 뒤로 가기(제스처 포함)도 같은 동작.
        root.findViewById<Button>(R.id.btnBack).visibility = if (index == 0) View.GONE else View.VISIBLE
        return title
    }
}
