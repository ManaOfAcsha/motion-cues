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
import io.github.manaofacsha.ridedots.i18n.T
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

    /** v0.10.0 아이콘 + 한 줄(큰 글씨). 아이콘은 낭독하지 않는다. */
    fun iconLine(icon: String, t: CharSequence, onAccent: Boolean = false) = TextView(ctx, null, 0, R.style.Bd_Text).apply {
        text = "$icon  $t"
        contentDescription = t
        textSize = 17f
        setPadding(0, px(6), 0, 0)
        if (onAccent) setTextColor(ctx.getColor(R.color.bd_ink))
    }

    /**
     * v0.11.2 강조 카드 안 '읽는 글자'만 테마 글자색(bd_ink)으로. 누르는 것(Button·체크·칩·스위치 = CompoundButton 도 Button)은
     * 건드리지 않는다 — 그것들은 자기 바탕(칩 면)이 상태마다 바뀌므로 상태별 색 selector(bd_chip_text 등)를 그대로 써야 한다.
     * (v0.10.0 회장 제보 "멀미 점수 보내기 미선택일 때 글자가 안 보인다": 카드 전체를 검정으로 칠해 다크 모드 빈 체크 칩에서 1.1:1)
     */
    fun ink(v: View) {
        if (v is TextView && v !is Button) v.setTextColor(ctx.getColor(R.color.bd_ink))
    }

    /** v0.10.0 '자세히 ▸' + 접힌 내용(처음엔 접힘). 반환한 두 뷰를 차례로 붙인다. */
    fun fold(vararg kids: View): List<View> {
        val box = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; kids.forEach { addView(it) } }
        val toggle = Button(ctx, null, 0, R.style.Bd_TextButton).apply { setPadding(0, 0, px(8), 0) }
        Fold.bind(toggle, box)
        return listOf(toggle, box)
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
        BdDialog.show(this, BdDialog.Spec(null, msg, T.r("확인", "OK")), onPositive = { finish() }, onDismiss = { finish() })
    }
    override fun join(c: ResearchSchema.Consent) {
        if (Research.join(this, c)) { step = 4; show() }
        else Toast.makeText(this, T.r("참여를 시작하지 못했어요", "Couldn't join the study"), Toast.LENGTH_LONG).show()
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
            1 -> question(b, col, a, step, ConsentText.AGE_Q, T.r("네, 만 19세 이상이에요", "Yes, I'm 19 or older"), ConsentText.AGE_NO)
            2 -> question(b, col, a, step, ConsentText.KOREA_Q, T.r("네, 대한민국에 살아요", "Yes, I live in South Korea"), ConsentText.KOREA_NO)
            3 -> consents(b, col, a, checked)
            else -> done(b, col, a, offerProfile)
        }
        return sv
    }

    private fun onAccent(b: Bd, t: CharSequence) = b.body(t).apply { setTextColor(b.ctx.getColor(R.color.bd_ink)) }

    private fun stepTag(n: Int) = T.r("연구 참여 $n/4", "Study $n/4")
    private val privacyLabel get() = T.r("개인정보처리방침", "Privacy policy")

    private fun intro(b: Bd, col: LinearLayout, a: Actions) {
        col.addView(b.tag(stepTag(1)))
        col.addView(b.title(ConsentText.INTRO_TITLE))
        val card = b.card(R.drawable.bd_card_sky, *ConsentText.INTRO_SHORT.map { (i, t) -> b.iconLine(i, t, onAccent = true) }.toTypedArray())
        b.fold(*ConsentText.INTRO.map { onAccent(b, Bd.rich("• $it")) }.toTypedArray()).forEach { card.addView(it.also { v -> b.ink(v) }) }
        col.addView(card)
        col.addView(b.button(T.r("다음", "Next"), R.style.Bd_Button_Yellow) { a.next() })
        col.addView(b.button(ConsentText.LATER_BUTTON) { a.later() })
        col.addView(b.button(privacyLabel, R.style.Bd_Button_Link) { a.privacy() })
    }

    private fun question(b: Bd, col: LinearLayout, a: Actions, step: Int, q: String, yes: String, noMsg: String) {
        col.addView(b.tag(stepTag(step + 1)))
        col.addView(b.title(q))
        col.addView(b.button(yes, R.style.Bd_Button_Yellow) { a.next() })
        col.addView(b.button(T.r("아니요", "No")) { a.refuse(noMsg) })
    }

    private fun consents(b: Bd, col: LinearLayout, a: Actions, preChecked: Set<ConsentText.Item>) {
        val on = preChecked.toMutableSet()
        col.addView(b.tag(stepTag(4)))
        col.addView(b.title(T.r("무엇에 동의하나요?", "What are you agreeing to?")))
        col.addView(b.muted(T.r("필수 항목 2개에 동의하면 참여할 수 있어요", "Agree to the 2 required items to join")))
        // 문구는 getter 라 부를 때마다 새로 만든다. 같은 화면 안에서는 한 번 만든 것을 같이 쓴다.
        val ride = ConsentText.RIDE; val overseas = ConsentText.OVERSEAS; val health = ConsentText.HEALTH; val profile = ConsentText.PROFILE
        var join: Button? = null
        fun refresh() { join?.isEnabled = ride in on && overseas in on }
        for (item in listOf(ride, overseas, health, profile)) {
            val card = b.card(if (item == health) R.drawable.bd_card_pink else R.drawable.bd_card_surface)
            card.addView(b.tag(item.tag))
            card.addView(b.heading(item.headline).apply { if (android.os.Build.VERSION.SDK_INT >= 28) isAccessibilityHeading = true })
            // 핵심 고지(무엇·왜·얼마나·거부권)는 늘 보이게 한 줄씩. 전문은 접어 둔다(지우지 않음).
            for ((k, v) in item.short) card.addView(b.body(Bd.rich("**$k** $v")))
            val full = mutableListOf<View>(b.body(Bd.rich("**${item.title}**")))
            for ((what, why, keep) in item.rows) {
                full += b.body(Bd.rich("**${ConsentText.K_WHAT}** $what"))
                full += b.body(Bd.rich("**${ConsentText.K_WHY}** $why"))
                full += b.body(Bd.rich("**${ConsentText.K_KEEP}** $keep"))
            }
            full += b.muted(item.note)
            b.fold(*full.toTypedArray()).forEach { card.addView(it) }
            card.addView(b.check(Bd.rich(item.check)) { c -> if (c) on += item else on -= item; refresh() }.apply { isChecked = item in on })
            // v0.11.0: 예전엔 분홍 카드 안 글자를 전부 검정으로 칠해 다크 모드 체크 칩(어두운 면) 글자가 사라졌다(1.1:1).
            // 이제 카드는 옅은 톤이라 각 글자는 원래 색(테마·칩 상태색)을 그대로 쓴다.
            col.addView(card)
        }
        val where = b.card(R.drawable.bd_card_lime, *ConsentText.WHERE_SHORT.map { (i, t) -> b.iconLine(i, t, onAccent = true) }.toTypedArray())
        b.fold(*ConsentText.WHERE.map { onAccent(b, "• $it") }.toTypedArray()).forEach { v ->
            b.ink(v); where.addView(v)
        }
        col.addView(where)
        col.addView(b.button(privacyLabel, R.style.Bd_Button_Link) { a.privacy() })
        join = b.button(ConsentText.JOIN_BUTTON, R.style.Bd_Button_Yellow) {
            a.join(ResearchSchema.Consent(ride = ride in on, health = health in on, profile = profile in on,
                overseas = overseas in on, age19 = true, korea = true))
        }
        col.addView(join!!)
        col.addView(b.button(ConsentText.LATER_BUTTON) { a.later() })
        refresh()
    }

    private fun done(b: Bd, col: LinearLayout, a: Actions, offerProfile: Boolean) {
        col.addView(b.title(T.r("고마워요", "Thank you")))
        val card = b.card(R.drawable.bd_card_lime,
            b.iconLine("✓", T.r("탑승이 끝나면 요약을 보내요", "A summary is sent after each ride"), onAccent = true),
            b.iconLine("👀", T.r("내 기록 › 보낸 데이터 보기", "My records › View sent data"), onAccent = true))
        b.fold(onAccent(b, T.r(
            "탑승 끝에 한 번 누르기를 물었다면 답한 뒤에 보내고, 아니면 하루 뒤에 보내요. 참여를 시작하기 전에 탄 기록은 보내지 않아요. '그만두기'도 내 기록 탭 > 연구 참여에 있어요.",
            "If you're asked for a one-tap rating after a ride, the summary is sent after you answer. Otherwise it's sent a day later. Rides from before you joined are not sent. \"Leave the study\" is also in My records tab > Study.")))
            .forEach { v -> b.ink(v); card.addView(v) }
        col.addView(card)
        if (offerProfile) col.addView(b.button(PROFILE_TITLE, R.style.Bd_Button_Yellow) { a.profile() })
        col.addView(b.button(T.r("닫기", "Close")) { a.later() })
    }

    val PROFILE_TITLE: String get() = T.r("내 정보 입력 (선택)", "About you (optional)")
}

/** 1회성 프로필(선택): 나이대·성별·MSSQ-short(프로필 동의), 편두통·어지럼 진단 여부(건강 동의). 언제든 고침. */
class ProfileActivity : Activity() {
    // 영어는 MSSQ-short 원문(Golding 2006)의 항목 이름을 따른다.
    private val mssqItems get() = listOf(
        T.r("승용차", "Cars"), T.r("버스, 고속버스", "Buses or coaches"), T.r("기차", "Trains"), T.r("비행기", "Aircraft"),
        T.r("작은 배", "Small boats"), T.r("큰 배(여객선)", "Ships (e.g. ferries)"), T.r("놀이터 그네", "Swings in playgrounds"),
        T.r("놀이터 회전기구", "Roundabouts in playgrounds"), T.r("놀이공원 놀이기구", "Big dippers, funfair rides"))
    private val mssqScale get() = listOf("t" to T.r("안 타 봄", "Never tried"), "0" to T.r("0 전혀", "0 Never"), "1" to T.r("1 드물게", "1 Rarely"),
        "2" to T.r("2 가끔", "2 Sometimes"), "3" to T.r("3 자주", "3 Frequently"))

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
        val na = T.r("답하지 않음", "Prefer not to say")
        col.addView(b.title(ConsentViews.PROFILE_TITLE))
        col.addView(b.muted(T.r("모두 선택이에요. 비워 둬도 돼요", "All optional. You can leave any of them blank")))
        if (c.profile) {
            col.addView(b.card(R.drawable.bd_card_surface, b.heading(T.r("나이대", "Age group")),
                b.chips(listOf("19-29" to T.r("19~29세", "19 to 29"), "30s" to T.r("30대", "30s"), "40s" to T.r("40대", "40s"), "50s" to T.r("50대", "50s"),
                    "60s" to T.r("60대", "60s"), "70+" to T.r("70세 이상", "70 or older"), "na" to na), age) { age = it }))
            col.addView(b.card(R.drawable.bd_card_surface, b.heading(T.r("성별", "Sex")),
                b.chips(listOf("f" to T.r("여성", "Female"), "m" to T.r("남성", "Male"), "na" to na), sex) { sex = it }))
            val mssq = b.card(R.drawable.bd_card_surface, b.heading(T.r("평소 멀미 (MSSQ)", "Usual motion sickness (MSSQ)")),
                b.muted(T.r("얼마나 자주 멀미했나요?", "How often did you feel sick or nauseated?")))
            val scale = mssqScale
            val childLabel = T.r("12살 이전", "before age 12")
            val adultLabel = T.r("최근 10년", "last 10 years")
            mssqItems.forEachIndexed { i, name ->
                mssq.addView(b.body(Bd.rich("**${i + 1}. $name** ($childLabel)")))
                mssq.addView(b.chips(scale, child[i].toString().takeIf { it != "n" }) { child[i] = it[0] })
                mssq.addView(b.body(Bd.rich("**${i + 1}. $name** ($adultLabel)")))
                mssq.addView(b.chips(scale, adult[i].toString().takeIf { it != "n" }) { adult[i] = it[0] })
            }
            mssq.addView(b.muted(T.r("출처: ", "Source: ") + "Golding JF (2006) Motion sickness susceptibility questionnaire revised (MSSQ-short)."))
            col.addView(mssq)
        }
        if (c.health) {
            col.addView(b.card(R.drawable.bd_card_pink, b.heading(T.r("편두통, 어지럼 진단", "Migraine or dizziness diagnosis")),
                b.body(T.r("진단받은 적이 있나요?", "Have you ever been diagnosed with either?")).apply { setTextColor(getColor(R.color.bd_ink)) },
                b.chips(listOf("yes" to T.r("예", "Yes"), "no" to T.r("아니요", "No"), "na" to na), migraine) { migraine = it }))
        }
        col.addView(b.button(T.r("저장", "Save"), R.style.Bd_Button_Yellow) {
            val cs = String(child).takeIf { it != "nnnnnnnnn" }
            val ad = String(adult).takeIf { it != "nnnnnnnnn" }
            Research.setProfile(this, ResearchSchema.Profile(age, sex, cs, ad, migraine))
            Toast.makeText(this, T.r("저장했어요", "Saved"), Toast.LENGTH_SHORT).show()
            finish()
        })
        col.addView(b.button(T.r("나중에", "Later")) { finish() })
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
            col.addView(b.title(T.r("보낸 데이터", "Sent data")))
            col.addView(b.muted(T.r("이 폰에 남긴 사본이에요. 여기 없으면 보내지 않은 거예요", "A copy kept on this phone. If something isn't here, it wasn't sent")))
            val queued = s.pending.count { it.method == "create" }
            col.addView(b.tag(T.r("보냄 ${s.sent.size}건, 보낼 예정 ${queued}건", "Sent ${s.sent.size}, waiting $queued") +
                if (s.rejected > 0) T.r(", 서버가 거절 ${s.rejected}건", ", rejected by server ${s.rejected}") else ""))
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA)
            fun kind(k: String) = when (k) {
                "consent" -> T.r("동의 기록", "Consent record"); "profile" -> T.r("내 정보", "About you")
                "ride" -> T.r("탑승 요약", "Ride summary"); "deletion" -> T.r("삭제 요청", "Deletion request"); else -> k
            }
            s.pending.filter { it.method == "create" }.forEach { op ->
                col.addView(b.card(R.drawable.bd_card_yellow,
                    b.heading(T.r("보낼 예정: ${kind(op.kind)}", "Waiting: ${kind(op.kind)}")).apply { setTextColor(ctx.getColor(R.color.bd_ink)) },
                    b.body(ResearchSchema.describe(op.fields.orEmpty())).apply { setTextColor(ctx.getColor(R.color.bd_ink)) }))
            }
            s.sent.sortedByDescending { it.sentMs }.forEach { x ->
                val at = fmt.format(Date(x.sentMs))
                col.addView(b.card(R.drawable.bd_card_surface,
                    b.heading(T.r("${kind(x.kind)}, $at 보냄", "${kind(x.kind)}, sent $at")),
                    b.body(ResearchSchema.describe(x.fields))))
            }
            if (s.sent.isEmpty() && queued == 0) col.addView(b.body(T.r("아직 보낸 게 없어요", "Nothing sent yet")))
            col.addView(b.button(T.r("닫기", "Close")) { close() })
            return sv
        }
    }
}
