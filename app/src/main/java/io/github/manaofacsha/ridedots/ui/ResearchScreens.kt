package io.github.manaofacsha.ridedots.ui

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.manaofacsha.ridedots.R
import io.github.manaofacsha.ridedots.research.ConsentText
import io.github.manaofacsha.ridedots.research.Research
import io.github.manaofacsha.ridedots.research.ResearchSchema
import io.github.manaofacsha.ridedots.research.ResearchStore
import io.github.manaofacsha.ridedots.ui.widget.FlowLayout
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 연구 화면들이 같이 쓰는 네오 브루탈리즘 조각(코드로 만든다 — 단계가 바뀌는 화면이라 XML 보다 짧다). */
class Bd(val ctx: Context) {
    private val dp = ctx.resources.displayMetrics.density
    fun px(v: Int) = (v * dp).toInt()

    fun page(): Pair<ScrollView, LinearLayout> {
        val col = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(px(16), px(16), px(16), px(32))
        }
        val sv = ScrollView(ctx).apply {
            setBackgroundColor(ctx.getColor(R.color.bd_bg))
            fitsSystemWindows = true
            addView(col)
        }
        return sv to col
    }

    fun title(t: String) = TextView(ctx, null, 0, R.style.Bd_Text_Title).apply { text = t }
    fun heading(t: String) = TextView(ctx, null, 0, R.style.Bd_Text_Heading).apply { text = t; setPadding(0, px(4), 0, 0) }
    fun body(t: CharSequence) = TextView(ctx, null, 0, R.style.Bd_Text).apply { text = t; setPadding(0, px(4), 0, 0) }
    fun muted(t: CharSequence) = TextView(ctx, null, 0, R.style.Bd_Text_Muted).apply { text = t; setPadding(0, px(4), 0, 0) }
    fun tag(t: String) = TextView(ctx, null, 0, R.style.Bd_Tag).apply { text = t }

    fun card(bg: Int = R.drawable.bd_card_surface, vararg kids: View) = LinearLayout(ctx, null, 0, R.style.Bd_Card).apply {
        orientation = LinearLayout.VERTICAL
        setBackgroundResource(bg)
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(16) }
        setPadding(px(16), px(16), px(16), px(16))
        kids.forEach { addView(it) }
    }

    fun button(t: String, style: Int = R.style.Bd_Button, onClick: () -> Unit) = Button(ctx, null, 0, style).apply {
        text = t
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(12) }
        setOnClickListener { onClick() }
    }

    fun check(t: CharSequence, onChange: (Boolean) -> Unit) = CheckBox(ctx, null, 0, R.style.Bd_Check).apply {
        text = t
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = px(12) }
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }

    /** 칩 여러 개 중 하나만(직접 관리 — FlowLayout 은 RadioGroup 이 아니므로). */
    fun chips(options: List<Pair<String, String>>, selected: String?, onPick: (String) -> Unit): FlowLayout {
        val flow = FlowLayout(ctx)
        val buttons = mutableListOf<Pair<String, RadioButton>>()
        for ((value, label) in options) {
            val rb = RadioButton(ctx, null, 0, R.style.Bd_Chip).apply {
                text = label; id = View.generateViewId(); isChecked = value == selected
            }
            rb.setOnClickListener {
                buttons.forEach { (v, b) -> b.isChecked = v == value }
                onPick(value)
            }
            buttons += value to rb
            flow.addView(rb)
        }
        return flow
    }

    companion object {
        /** **굵게** 표시만 지원하는 아주 작은 마크다운 */
        fun rich(s: String): CharSequence {
            val out = SpannableStringBuilder()
            val parts = s.split("**")
            parts.forEachIndexed { i, p ->
                val st = out.length
                out.append(p)
                if (i % 2 == 1) out.setSpan(StyleSpan(Typeface.BOLD), st, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            return out
        }
    }
}

/**
 * 연구 참여 동의(눈에 띄는 고지 → 만 19세 → 한국 거주 → 항목별 동의 → 완료). 기본은 참여 안 함.
 * '나중에'는 동의 버튼과 같은 크기. 필수 2개를 체크해야만 참여 버튼이 켜진다. 미리 체크해 두지 않는다.
 * 화면 만들기는 [ConsentViews](화면 캡처 테스트도 같은 코드를 쓴다), 동작은 이 Activity.
 */
class ConsentActivity : Activity(), ConsentViews.Actions {
    private var step = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        step = savedInstanceState?.getInt("step") ?: 0
        if (Research.state(this).phase != ResearchStore.Phase.NONE && step < 4) { finish(); return }
        show()
    }

    override fun onSaveInstanceState(out: Bundle) { super.onSaveInstanceState(out); out.putInt("step", if (step == 3) 0 else step) }

    private fun show() {
        val c = Research.state(this).consent
        setContentView(ConsentViews.build(this, step, this, offerProfile = c != null && (c.profile || c.health)))
    }

    override fun next() { step += 1; show() }
    override fun later() = finish()
    override fun privacy() { SystemActions.openUrl(this, ConsentText.PRIVACY_URL) }
    override fun refuse(msg: String) {
        BdDialog.show(this, BdDialog.Spec(null, msg, "확인"), onPositive = { finish() }, onDismiss = { finish() })
    }
    override fun join(c: ResearchSchema.Consent) {
        if (Research.join(this, c)) { step = 4; show() }
        else Toast.makeText(this, "참여를 시작하지 못했어요. 이미 참여 중인지 확인해 주세요.", Toast.LENGTH_LONG).show()
    }
    override fun profile() { startActivity(android.content.Intent(this, ProfileActivity::class.java)); finish() }
}

object ConsentViews {
    interface Actions {
        fun next(); fun later(); fun privacy(); fun refuse(msg: String); fun join(c: ResearchSchema.Consent); fun profile()
    }

    fun build(ctx: Context, step: Int, a: Actions, offerProfile: Boolean = false, checked: Set<ConsentText.Item> = emptySet()): View {
        val b = Bd(ctx)
        val (sv, col) = b.page()
        when (step) {
            0 -> intro(b, col, a)
            1 -> question(b, col, a, step, ConsentText.AGE_Q, "네, 만 19세 이상이에요", ConsentText.AGE_NO)
            2 -> question(b, col, a, step, ConsentText.KOREA_Q, "네, 대한민국에 살아요", ConsentText.KOREA_NO)
            3 -> consents(b, col, a, checked)
            else -> done(b, col, a, offerProfile)
        }
        return sv
    }

    private fun onAccent(b: Bd, t: CharSequence) = b.body(t).apply { setTextColor(b.ctx.getColor(R.color.bd_on_accent)) }

    private fun intro(b: Bd, col: LinearLayout, a: Actions) {
        col.addView(b.tag("연구 참여 · 1/4"))
        col.addView(b.title(ConsentText.INTRO_TITLE))
        col.addView(b.card(R.drawable.bd_card_sky, *ConsentText.INTRO.map { onAccent(b, Bd.rich("• $it")) }.toTypedArray()))
        col.addView(b.button("개인정보처리방침 전문 보기", R.style.Bd_Button_Link) { a.privacy() })
        col.addView(b.button("다음", R.style.Bd_Button_Yellow) { a.next() })
        col.addView(b.button(ConsentText.LATER_BUTTON) { a.later() })
    }

    private fun question(b: Bd, col: LinearLayout, a: Actions, step: Int, q: String, yes: String, noMsg: String) {
        col.addView(b.tag("연구 참여 · ${step + 1}/4"))
        col.addView(b.title(q))
        col.addView(b.button(yes, R.style.Bd_Button_Yellow) { a.next() })
        col.addView(b.button("아니요") { a.refuse(noMsg) })
    }

    private fun consents(b: Bd, col: LinearLayout, a: Actions, preChecked: Set<ConsentText.Item>) {
        val on = preChecked.toMutableSet()
        col.addView(b.tag("연구 참여 · 4/4"))
        col.addView(b.title("무엇에 동의하나요?"))
        col.addView(b.muted("항목마다 따로 골라 주세요. 필수 두 개에 동의해야 참여할 수 있고, 선택은 안 해도 돼요. 연구 참여 자체를 안 해도 앱은 똑같아요."))
        var join: Button? = null
        fun refresh() { join?.isEnabled = ConsentText.RIDE in on && ConsentText.OVERSEAS in on }
        for (item in ConsentText.ITEMS) {
            val card = b.card(if (item == ConsentText.HEALTH) R.drawable.bd_card_pink else R.drawable.bd_card_surface)
            card.addView(b.tag(item.tag))
            card.addView(b.heading(item.title))
            for ((what, why, keep) in item.rows) {
                card.addView(b.body(Bd.rich("**무엇을** $what")))
                card.addView(b.body(Bd.rich("**왜** $why")))
                card.addView(b.body(Bd.rich("**얼마나** $keep")))
            }
            card.addView(b.muted(item.note))
            card.addView(b.check(Bd.rich(item.check)) { c -> if (c) on += item else on -= item; refresh() }.apply { isChecked = item in on })
            col.addView(card)
        }
        col.addView(b.card(R.drawable.bd_card_lime, *ConsentText.WHERE.map { onAccent(b, "• $it") }.toTypedArray()))
        col.addView(b.button("개인정보처리방침 전문 보기", R.style.Bd_Button_Link) { a.privacy() })
        join = b.button(ConsentText.JOIN_BUTTON, R.style.Bd_Button_Yellow) {
            a.join(ResearchSchema.Consent(ride = ConsentText.RIDE in on, health = ConsentText.HEALTH in on, profile = ConsentText.PROFILE in on,
                overseas = ConsentText.OVERSEAS in on, age19 = true, korea = true))
        }
        col.addView(join!!)
        col.addView(b.button(ConsentText.LATER_BUTTON) { a.later() })
        refresh()
    }

    private fun done(b: Bd, col: LinearLayout, a: Actions, offerProfile: Boolean) {
        col.addView(b.title("참여해 주셔서 고마워요"))
        col.addView(b.card(R.drawable.bd_card_lime,
            onAccent(b, "이제 탑승이 끝나면(한 번 누르기를 물었으면 답하거나 하루 뒤) 요약이 연구 서버로 가요. 보낸 내용은 내 기록 탭 > 연구 참여 > '보낸 데이터 보기'에서 볼 수 있어요."),
            onAccent(b, "참여를 시작하기 전에 탄 기록은 보내지 않아요. 그만두기도 같은 곳에 있어요."),
        ))
        if (offerProfile) col.addView(b.button("나에 대한 질문 답하기 (1~2분, 선택)", R.style.Bd_Button_Yellow) { a.profile() })
        col.addView(b.button("닫기") { a.later() })
    }
}

/** 1회성 프로필(선택): 나이대·성별·MSSQ-short(프로필 동의), 편두통·어지럼 진단 여부(건강 동의). 언제든 고침. */
class ProfileActivity : Activity() {
    private val mssqItems = listOf("승용차", "버스·고속버스", "기차", "비행기", "작은 배", "큰 배(여객선)", "놀이터 그네", "놀이터 회전기구", "놀이공원 놀이기구")
    private val mssqScale = listOf("t" to "안 타 봄", "0" to "0 전혀", "1" to "1 드물게", "2" to "2 가끔", "3" to "3 자주")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val s = Research.state(this)
        val c = s.consent
        if (s.phase != ResearchStore.Phase.ACTIVE || c == null || !(c.profile || c.health)) { finish(); return }
        val p0 = s.profile ?: ResearchSchema.Profile()
        var age = p0.ageBand; var sex = p0.sex; var migraine = p0.migraine
        val child = (p0.mssqChild ?: "nnnnnnnnn").toCharArray()
        val adult = (p0.mssqAdult ?: "nnnnnnnnn").toCharArray()

        val b = Bd(this)
        val (sv, col) = b.page()
        col.addView(b.title("나에 대한 질문 (선택)"))
        col.addView(b.muted("모두 선택이에요. 모르겠거나 답하기 싫으면 비워 두거나 '답하지 않음'을 고르세요. 저장하면 예전 답은 서버에서 지우고 새 답으로 바꿔요."))
        if (c.profile) {
            col.addView(b.card(R.drawable.bd_card_surface, b.heading("나이대"),
                b.chips(listOf("19-29" to "19~29세", "30s" to "30대", "40s" to "40대", "50s" to "50대", "60s" to "60대", "70+" to "70세 이상", "na" to "답하지 않음"), age) { age = it }))
            col.addView(b.card(R.drawable.bd_card_surface, b.heading("성별"),
                b.chips(listOf("f" to "여성", "m" to "남성", "na" to "답하지 않음"), sex) { sex = it }))
            val mssq = b.card(R.drawable.bd_card_surface, b.heading("평소 멀미 정도 (MSSQ 단축형)"),
                b.muted("각 탈것에서 멀미(메스꺼움·구역질)를 얼마나 자주 느꼈나요? 12살 이전과 최근 10년을 따로 골라 주세요. 타 본 적이 없으면 '안 타 봄'."))
            mssqItems.forEachIndexed { i, name ->
                mssq.addView(b.body(Bd.rich("**${i + 1}. $name** · 12살 이전")))
                mssq.addView(b.chips(mssqScale, child[i].toString().takeIf { it != "n" }) { child[i] = it[0] })
                mssq.addView(b.body(Bd.rich("**${i + 1}. $name** · 최근 10년")))
                mssq.addView(b.chips(mssqScale, adult[i].toString().takeIf { it != "n" }) { adult[i] = it[0] })
            }
            mssq.addView(b.muted("출처: Golding JF (2006) Motion sickness susceptibility questionnaire revised (MSSQ-short)."))
            col.addView(mssq)
        }
        if (c.health) {
            col.addView(b.card(R.drawable.bd_card_pink, b.heading("편두통·어지럼 진단 (건강 정보)"),
                b.body("의사에게 편두통이나 어지럼증(전정 질환) 진단을 받은 적이 있나요?").apply { setTextColor(getColor(R.color.bd_on_accent)) },
                b.chips(listOf("yes" to "예", "no" to "아니요", "na" to "답하지 않음"), migraine) { migraine = it }))
        }
        col.addView(b.button("저장", R.style.Bd_Button_Yellow) {
            val cs = String(child).takeIf { it != "nnnnnnnnn" }
            val ad = String(adult).takeIf { it != "nnnnnnnnn" }
            Research.setProfile(this, ResearchSchema.Profile(age, sex, cs, ad, migraine))
            Toast.makeText(this, "저장했어요. 고마워요!", Toast.LENGTH_SHORT).show()
            finish()
        })
        col.addView(b.button("나중에") { finish() })
        setContentView(sv)
    }
}

/** '보낸 데이터 보기' — 서버는 읽기를 막아 두었으므로 이 휴대폰에 남긴 사본(보낸 것 + 보낼 예정)을 보여 준다. */
class SentDataActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(build(this, Research.state(this)) { finish() })
    }

    companion object {
        fun build(ctx: Context, s: ResearchStore.State, close: () -> Unit): View {
            val b = Bd(ctx)
            val (sv, col) = b.page()
            col.addView(b.title("보낸 데이터 보기"))
            col.addView(b.muted("연구 서버는 앱에서 아무도(나 자신도) 읽을 수 없게 막아 두었어요. 그래서 이 화면은 보낼 때 이 휴대폰에 남긴 사본이에요. 여기 없는 것은 보내지 않았어요."))
            col.addView(b.tag("보냄 ${s.sent.size}건 · 보낼 예정 ${s.pending.count { it.method == "create" }}건" +
                if (s.rejected > 0) " · 서버가 거절 ${s.rejected}건" else ""))
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
            fun kind(k: String) = when (k) { "consent" -> "동의 기록"; "profile" -> "나에 대한 정보"; "ride" -> "탑승 요약"; "deletion" -> "삭제 요청"; else -> k }
            s.pending.filter { it.method == "create" }.forEach { op ->
                col.addView(b.card(R.drawable.bd_card_yellow,
                    b.heading("보낼 예정 · ${kind(op.kind)}").apply { setTextColor(ctx.getColor(R.color.bd_on_accent)) },
                    b.body(ResearchSchema.describe(op.fields.orEmpty())).apply { setTextColor(ctx.getColor(R.color.bd_on_accent)) }))
            }
            s.sent.sortedByDescending { it.sentMs }.forEach { x ->
                col.addView(b.card(R.drawable.bd_card_surface,
                    b.heading("${kind(x.kind)} · ${fmt.format(Date(x.sentMs))} 보냄"),
                    b.body(ResearchSchema.describe(x.fields))))
            }
            if (s.sent.isEmpty() && s.pending.none { it.method == "create" }) col.addView(b.body("아직 보낸 것이 없어요."))
            col.addView(b.button("닫기") { close() })
            return sv
        }
    }
}
