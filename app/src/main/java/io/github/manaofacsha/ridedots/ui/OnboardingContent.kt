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

    /**
     * v0.10.0 글 줄이기(docs/UX.md §11): 제목 ≤ 약 10자 · 본문 한 줄 · 주 버튼은 동사 2~4자.
     * [note] = 작은 글씨 한 줄(첫 단계의 '의료기기 아님·운전 중 금지' 고지 — 앱 전체에서 여기 한 번).
     */
    data class Ui(
        val ill: Int, val title: String, val body: String,
        val primary: String, val secondary: String?,
        val result: String?, val resultOk: Boolean,
        val note: String? = null,
    )

    /** 첫 실행 고지(한 번만). 화면들에는 ⓘ 로만 남긴다. */
    const val FIRST_RUN_NOTICE = "실험용 앱 · 의료기기 아님 · 운전 중엔 쓰지 마세요"

    fun of(
        step: Step, overlayOk: Boolean, notifOk: Boolean, batteryOk: Boolean, tried: Boolean,
        notifPermanentlyDenied: Boolean, tileResult: Boolean?, sdk: Int, samsung: Boolean = false,
    ): Ui = when (step) {
        Step.INTRO -> Ui(R.drawable.ill_dots, "멀미를 미리 알려요",
            "화면 옆 점이 차의 흔들림을 보여 줘요",
            "다음", null, null, true, note = FIRST_RUN_NOTICE)
        Step.OVERLAY -> {
            val ok = overlayOk
            Ui(R.drawable.ill_overlay, "다른 앱 위에 표시",
                "1. 아래 '설정 열기' 누르기\n2. RideDots 스위치 켜기\n3. 뒤로 가기",
                if (ok) "다음" else "설정 열기",
                if (ok) null else "나중에",
                when { ok -> "켜졌어요"; tried -> "아직 꺼져 있어요"; else -> null },
                ok)
        }
        Step.NOTIF -> {
            val ok = notifOk
            Ui(R.drawable.ill_bell, "알림 허용",
                "알림에서 바로 '정지'할 수 있어요",
                if (ok) "다음" else if (notifPermanentlyDenied) "설정 열기" else "허용",
                if (ok) null else "나중에",
                when {
                    ok -> "허용됐어요"
                    notifPermanentlyDenied || tried -> "괜찮아요. 타일로도 꺼요"
                    else -> null
                }, ok)
        }
        Step.BATTERY -> {
            // v0.3.1: 실제 허용 상태로 판정한다. 한 번 눌렀다고 '다음'으로 바꾸지 않는다(설정 안 했으면 계속 '설정하기').
            val ok = batteryOk
            Ui(R.drawable.ill_battery, "앱이 잠들지 않게",
                "뜨는 창에서 '허용'만 누르세요" + if (samsung) "\n삼성 폰은 나중에 설정 탭에서 한 번 더" else "",
                if (ok) "다음" else if (tried) "다시 설정" else "설정하기",
                if (ok) null else "나중에",
                when {
                    ok -> "허용됐어요"
                    tried -> "아직 안 됐어요"
                    else -> null
                }, ok)
        }
        Step.TILE -> Ui(R.drawable.ill_tile, "빠른 설정 타일",
            "위에서 쓸어 내려 바로 켜고 꺼요",
            when (tileResult) { null -> if (sdk >= 33) "타일 추가" else "방법 보기"; else -> "시작하기" },
            if (tileResult == null) "건너뛰기" else null,
            when (tileResult) { true -> "추가됐어요"; false -> SystemActions.TILE_MANUAL_STEPS; null -> null },
            tileResult == true,
            note = "이 안내는 도움말 탭에서 다시 볼 수 있어요")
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
        root.findViewById<TextView>(R.id.txtNote).apply {
            visibility = if (c.note == null) View.GONE else View.VISIBLE
            text = c.note
        }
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
