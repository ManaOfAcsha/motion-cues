package io.github.manaofacsha.ridedots.ui

import android.view.View
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.i18n.T

/** 온보딩 단계별 글·그림(순수 함수)과 그리기. 액티비티와 화면 캡처 테스트가 같이 쓴다. */
object OnboardingContent {
    enum class Step { INTRO, OVERLAY, NOTIF, BATTERY, TILE, STUDY }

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

    /** 간편 참여(동의 3판) 때 보여 주는 고지. 내용(보내는 것, 받지 않는 것, 보관 나라, 그만두기)은 그대로 두고 표기만 다듬는다. */
    val STUDY_BODY: String get() = T.r(
        "탑승 요약 숫자만 익명으로 보내요\n이름, 위치, 연락처는 받지 않아요\n익명 계정은 미국(Google)에 보관해요\n그만두면 보낸 기록을 지워요",
        "Only ride summary numbers are sent, anonymously\nNo name, location, or contacts are collected\nYour anonymous account is stored in the US (Google)\nIf you leave, the records you sent are deleted")

    /** 첫 실행 고지(한 번만). 화면들에는 ⓘ 로만 남긴다. */
    val FIRST_RUN_NOTICE: String get() = T.r(
        "실험용 앱이에요. 의료기기가 아니에요. 운전 중에는 쓰지 마세요.",
        "Experimental app. Not a medical device. Don't use it while driving.")

    /** 연구 참여 대상(간편 참여 단계와 홈 확인 창에서 같이 쓴다) */
    val STUDY_ELIGIBILITY: String get() = T.r(
        "만 19세 이상이고 한국에 사는 분만 참여할 수 있어요.",
        "Only people 19 or older who live in South Korea can join.")

    fun of(
        step: Step, overlayOk: Boolean, notifOk: Boolean, batteryOk: Boolean, tried: Boolean,
        notifPermanentlyDenied: Boolean, tileResult: Boolean?, sdk: Int, samsung: Boolean = false,
        participating: Boolean = false, joinFailed: Boolean = false,
    ): Ui {
        val next = T.r("다음", "Next")
        val later = T.r("나중에", "Later")
        val allowed = T.r("허용됐어요", "Allowed")
        return when (step) {
            Step.INTRO -> Ui(R.drawable.ill_dots, T.r("멀미를 미리 알려요", "Get warned before motion sickness"),
                T.r("화면 옆 점이 차의 흔들림을 보여 줘요", "Dots at the screen edges show how the vehicle moves"),
                next, null, null, true, note = FIRST_RUN_NOTICE)
            Step.OVERLAY -> {
                val ok = overlayOk
                Ui(R.drawable.ill_overlay, T.r("다른 앱 위에 표시", "Display over other apps"),
                    T.r("1. 아래 '설정 열기' 누르기\n2. RideDots 스위치 켜기\n3. 뒤로 가기",
                        "1. Tap \"Open settings\" below\n2. Turn on the RideDots switch\n3. Go back"),
                    if (ok) next else T.r("설정 열기", "Open settings"),
                    if (ok) null else later,
                    when { ok -> T.r("켜졌어요", "It's on"); tried -> T.r("아직 꺼져 있어요", "Still off"); else -> null },
                    ok)
            }
            Step.NOTIF -> {
                val ok = notifOk
                Ui(R.drawable.ill_bell, T.r("알림 허용", "Allow notifications"),
                    T.r("알림에서 바로 '정지'할 수 있어요", "You can tap \"Stop\" right in the notification"),
                    if (ok) next else if (notifPermanentlyDenied) T.r("설정 열기", "Open settings") else T.r("허용", "Allow"),
                    if (ok) null else later,
                    when {
                        ok -> allowed
                        notifPermanentlyDenied || tried -> T.r("괜찮아요. 타일로도 끌 수 있어요", "That's OK. You can also turn it off with the tile")
                        else -> null
                    }, ok)
            }
            Step.BATTERY -> {
                // v0.3.1: 실제 허용 상태로 판정한다. 한 번 눌렀다고 '다음'으로 바꾸지 않는다(설정 안 했으면 계속 '설정하기').
                val ok = batteryOk
                Ui(R.drawable.ill_battery, T.r("앱이 잠들지 않게", "Keep the app awake"),
                    T.r("뜨는 창에서 '허용'만 누르세요", "Just tap \"Allow\" in the pop-up") +
                        if (samsung) T.r("\n삼성 폰은 나중에 설정 탭에서 한 번 더 해 주세요", "\nOn Samsung phones, do it once more later in the Settings tab") else "",
                    if (ok) next else if (tried) T.r("다시 설정", "Try again") else T.r("설정하기", "Set up"),
                    if (ok) null else later,
                    when {
                        ok -> allowed
                        tried -> T.r("아직 안 됐어요", "Not yet")
                        else -> null
                    }, ok)
            }
            Step.TILE -> Ui(R.drawable.ill_tile, T.r("빠른 설정 타일", "Quick Settings tile"),
                T.r("위에서 쓸어 내려 바로 켜고 꺼요", "Swipe down from the top to turn it on or off"),
                when (tileResult) { null -> if (sdk >= 33) T.r("타일 추가", "Add tile") else T.r("방법 보기", "Show how"); else -> T.r("시작하기", "Get started") },
                if (tileResult == null) T.r("건너뛰기", "Skip") else null,
                when (tileResult) { true -> T.r("추가됐어요", "Added"); false -> SystemActions.TILE_MANUAL_STEPS; null -> null },
                tileResult == true)
            // v0.15.0 연구 참여는 따로 한 단계(선택). 보내는 것, 받지 않는 것, 보관 나라, 대상 나이를 화면에 다 적고 버튼 두 개로 묻는다.
            Step.STUDY -> Ui(R.drawable.ill_dots, T.r("연구 참여 (선택)", "Join the study (optional)"),
                STUDY_BODY,
                if (participating) T.r("시작하기", "Get started") else T.r("참여할게요", "Join"),
                if (participating) null else T.r("안 할래요", "Not now"),
                when {
                    participating -> T.r("참여 중이에요. 내 기록에서 언제든 그만둘 수 있어요", "You're in. You can leave anytime in My records")
                    joinFailed -> T.r("참여를 시작하지 못했어요. 나중에 내 기록에서 다시 해 보세요", "Couldn't join. Please try again later in My records")
                    else -> null
                },
                participating,
                note = STUDY_ELIGIBILITY + T.r(" 이 안내는 도움말 탭에서 다시 볼 수 있어요", " You can see this guide again in the Help tab"))
        }
    }

    /**
     * 반환: 제목 뷰(초점 이동용).
     * [onDot] 는 예전 호환용(v0.9.0 부터 진행 점은 보기만 — 누를 수 없는데 누를 수 있어 보이지 않게, 뒤로는 이전 버튼).
     */
    fun render(root: View, c: Ui, index: Int, n: Int, onDot: ((Int) -> Unit)? = null): TextView {
        val ctx = root.context
        root.findViewById<TextView>(R.id.txtStep).apply {
            text = "${index + 1} / $n"
            contentDescription = T.r("${n}단계 중 ${index + 1}단계", "Step ${index + 1} of $n")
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
