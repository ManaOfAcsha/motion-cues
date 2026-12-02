package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import io.github.manaofacsha.ridedots.R

/**
 * v0.12.0 폴더블·큰 화면 대응(설계: docs/FOLDABLE.md).
 *
 * 화면 틀(XML)은 하나만 두고, 실행할 때 '지금 창 크기'를 보고 배치만 바꾼다.
 * 펼치기·접기·회전·창 나누기마다 액티비티가 다시 만들어지므로 그때마다 새로 판단한다.
 * (화면 틀을 크기별로 복사하면 한쪽만 고쳐지는 일이 생겨서 — 이 앱은 화면 글을 자주 고친다.)
 *
 * 기준(안드로이드 창 크기 등급을 따르되, 두 칸은 실제 폴더블 가로 폭에 맞춤):
 * - 좁음(< 600dp, 일반 폰·접은 폴더블): 지금 그대로 — 아래 탭 막대, 한 줄.
 * - 중간(600dp 이상, 펼친 폴더블 세로 ≈ 673~707dp): 왼쪽 세로 탭(내비게이션 레일), 내용은 가운데 최대 600dp.
 *   두 칸으로 나누면 한 칸이 300dp 아래로 좁아져 큰 글·큰 버튼 원칙이 깨지므로 나누지 않는다.
 * - 넓음(800dp 이상 & 높이 480dp 이상, 펼친 폴더블 가로 ≈ 823~841dp·태블릿): 레일 + **홈 | 내 기록** 두 칸.
 *   (공식 '확장' 기준 840dp 를 그대로 쓰면 Z 폴드 가로(≈823~829dp)가 빠져서 800dp 로 잡았다 [추정 — 기기별 폭은 docs/FOLDABLE.md].)
 * - 가로로 돌린 일반 폰(높이 < 480dp): 레일(아래 탭 막대가 세로 공간을 먹지 않게) + 가운데 최대 600dp.
 */
object Adaptive {
    enum class Size { COMPACT, MEDIUM, EXPANDED }

    /**
     * 배치 방식.
     * - PHONE: 아래 탭, 한 줄 / RAIL: 왼쪽 세로 탭 + 가운데 한 줄 / RAIL_TWO_PANE: 세로 탭 + 홈|내 기록
     * - HINGE_SPLIT: 세로로 접히는 선이 있는 펼친 폴더블(책 모양) — 접히는 선에서 정확히 홈|내 기록을 나눈다(한쪽이 폰 한 대 폭).
     * - TABLETOP: 가로로 반쯤 접어 세워 둔 자세 — 위 칸은 보기(예보), 아래 칸은 누르기(시작/정지).
     */
    enum class Mode { PHONE, RAIL, RAIL_TWO_PANE, HINGE_SPLIT, TABLETOP }

    /** 접히는 선(창 좌표 px). WindowManager 의 FoldingFeature 를 옮긴 것(테스트에서 안드로이드 없이 쓰려고). */
    data class Hinge(val vertical: Boolean, val halfOpened: Boolean, val left: Int, val top: Int, val right: Int, val bottom: Int)

    data class Spec(
        val size: Size,
        /** 아래 탭 막대 대신 왼쪽 세로 탭 */
        val rail: Boolean,
        /** 홈과 내 기록을 나란히 */
        val twoPane: Boolean,
        /** 한 칸 내용의 최대 폭(dp). null 이면 제한 없음 */
        val maxContentDp: Int?,
        val mode: Mode = Mode.PHONE,
        val hinge: Hinge? = null,
    )

    const val MEDIUM_DP = 600
    const val TWO_PANE_DP = 800
    const val TWO_PANE_MIN_H_DP = 480
    const val MAX_CONTENT_DP = 600
    const val RAIL_DP = 96

    /** 접히는 선을 반영한 판단. 선이 없으면(일반 폰·태블릿·창 나누기) 크기만으로. */
    fun spec(widthDp: Int, heightDp: Int, hinge: Hinge?): Spec {
        val base = spec(widthDp, heightDp)
        if (hinge == null) return base
        if (!hinge.vertical && hinge.halfOpened) return base.copy(rail = false, twoPane = false, maxContentDp = null, mode = Mode.TABLETOP, hinge = hinge)
        if (hinge.vertical && widthDp >= MEDIUM_DP) return base.copy(rail = false, twoPane = true, maxContentDp = null, mode = Mode.HINGE_SPLIT, hinge = hinge)
        return base
    }

    /** 마지막으로 받은 접히는 선(같은 창 크기일 때만 재사용 — 다시 만들어질 때 깜빡임 줄이기) */
    @Volatile var lastHinge: Triple<Int, Int, Hinge?>? = null

    fun spec(widthDp: Int, heightDp: Int): Spec {
        val size = when {
            widthDp >= TWO_PANE_DP -> Size.EXPANDED
            widthDp >= MEDIUM_DP -> Size.MEDIUM
            else -> Size.COMPACT
        }
        val landscapePhone = widthDp > heightDp && heightDp < TWO_PANE_MIN_H_DP
        val rail = size != Size.COMPACT || landscapePhone
        val twoPane = widthDp >= TWO_PANE_DP && heightDp >= TWO_PANE_MIN_H_DP
        val mode = when { twoPane -> Mode.RAIL_TWO_PANE; rail -> Mode.RAIL; else -> Mode.PHONE }
        return Spec(size, rail, twoPane, if (rail) MAX_CONTENT_DP else null, mode)
    }

    fun current(a: Activity): Spec {
        val c = a.resources.configuration
        val h = lastHinge?.takeIf { it.first == c.screenWidthDp && it.second == c.screenHeightDp }?.third
        return spec(c.screenWidthDp, c.screenHeightDp, h)
    }

    /**
     * 메인 화면 배치를 바꾼다. [root] = activity_main 의 mainRoot. MainUi 를 만들기 **전에** 부른다(뷰 id 는 그대로라 MainUi 는 모른다).
     * 반환: 두 칸 모드일 때 홈·내 기록을 담은 묶음 뷰(아니면 null).
     */
    fun applyMain(root: LinearLayout, s: Spec): View? {
        val ctx = root.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val container = root.findViewById<FrameLayout>(R.id.tabContainer)
        val nav = root.findViewById<LinearLayout>(R.id.bottomNav)
        val divider = root.findViewById<View>(R.id.navDivider)
        var dual: LinearLayout? = null
        // 설정·도움말은 배치 방식에 따라 같은 id 가 스크롤(한 줄) 또는 목차+내용 묶음이 된다. 펼치기·접기로 다시 만들어질 때
        // 다른 종류의 뷰에 저장 상태를 되살리면 앱이 꺼진다(ClassCastException, v0.12.1 개발 중 에뮬레이터 재현).
        // 그래서 이 둘은 어떤 배치에서도 스크롤 위치를 저장·복원하지 않는다(대신 다시 만들어지면 맨 위부터).
        listOf(R.id.tabSettings, R.id.tabInfo).forEach { root.findViewById<View>(it)?.isSaveEnabled = false }

        if (s.rail) {
            root.orientation = LinearLayout.HORIZONTAL
            root.removeView(nav); root.removeView(divider)
            nav.orientation = LinearLayout.VERTICAL
            nav.gravity = Gravity.CENTER_HORIZONTAL or Gravity.TOP
            nav.setPadding(dp(8), dp(16), dp(8), dp(16))
            root.addView(nav, 0, LinearLayout.LayoutParams(dp(RAIL_DP), ViewGroup.LayoutParams.MATCH_PARENT))
            root.addView(divider, 1, LinearLayout.LayoutParams(divider.layoutParams.height, ViewGroup.LayoutParams.MATCH_PARENT))
            for (i in 0 until nav.childCount) {
                nav.getChildAt(i).layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    setMargins(0, dp(6), 0, dp(6))
                }
            }
            container.layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)
        }

        if (s.twoPane) {
            val home = root.findViewById<View>(R.id.tabHome)
            val research = root.findViewById<View>(R.id.tabResearch)
            container.removeView(home); container.removeView(research)
            val stroke = dp(3)
            val gap = inkLine(ctx)
            val d0 = LinearLayout(ctx).apply {
                id = R.id.dualPane
                orientation = LinearLayout.HORIZONTAL
                addView(home, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
                addView(gap, LinearLayout.LayoutParams(stroke, ViewGroup.LayoutParams.MATCH_PARENT))
                addView(research, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
            }
            dual = d0
            container.addView(d0, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            // 내 기록은 늘 오른쪽에 보이므로 탭에서 뺀다.
            root.findViewById<View>(R.id.navResearch).visibility = View.GONE
            // 접히는 선이 있으면 그 자리에서 정확히 나눈다(선 위에 글·버튼이 걸치지 않게).
            if (s.mode == Mode.HINGE_SPLIT) s.hinge?.let { h ->
                d0.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                    val loc = IntArray(2); v.getLocationInWindow(loc)
                    val leftW = (h.left - loc[0]).coerceIn(dp(200), (v.width - dp(200)).coerceAtLeast(dp(200)))
                    val gapW = (h.right - h.left).coerceAtLeast(stroke)
                    if (home.layoutParams.width != leftW || gap.layoutParams.width != gapW) v.post {
                        home.layoutParams = LinearLayout.LayoutParams(leftW, ViewGroup.LayoutParams.MATCH_PARENT)
                        gap.layoutParams = LinearLayout.LayoutParams(gapW, ViewGroup.LayoutParams.MATCH_PARENT)
                    }
                }
            }
        }

        // v0.12.1 넓은 화면의 설정·도움말: 한 줄로 넓게 두지 않고 왼쪽 목차 | 오른쪽 내용(회장 지적 2026-12-02).
        // 접히는 선이 있으면 목차와 내용도 그 선에서 나눠, 글·스위치가 선 위에 걸치지 않게 한다.
        if (s.twoPane) {
            listDetail(root, container, R.id.tabSettings, R.id.tabSettingsContent, s)
            listDetail(root, container, R.id.tabInfo, R.id.tabInfoContent, s)
        }

        // 테이블톱(가로로 반쯤 접어 세움): 홈의 위 칸 = 예보 등 보기, 아래 칸 = 큰 시작/정지(손 닿는 바닥 쪽).
        if (s.mode == Mode.TABLETOP) s.hinge?.let { h ->
            val home = root.findViewById<View>(R.id.tabHome)
            val toggle = root.findViewById<View>(R.id.btnToggle)
            (toggle.parent as ViewGroup).removeView(toggle)
            container.removeView(home)
            val bottom = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(16), dp(24), dp(16))
                addView(toggle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            }
            val gap = inkLine(ctx)
            val split = LinearLayout(ctx).apply {
                id = R.id.dualPane
                orientation = LinearLayout.VERTICAL
                addView(home, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(gap, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(3)))
                addView(bottom, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            }
            container.addView(split, 0, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            split.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val loc = IntArray(2); v.getLocationInWindow(loc)
                val topH = (h.top - loc[1]).coerceIn(dp(120), (v.height - dp(120)).coerceAtLeast(dp(120)))
                val gapH = (h.bottom - h.top).coerceAtLeast(dp(3))
                if (home.layoutParams.height != topH || gap.layoutParams.height != gapH) v.post {
                    home.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, topH)
                    gap.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, gapH)
                }
            }
            dual = split
        }

        // 넓은 화면에서 글 한 줄이 너무 길어지지 않게: 각 탭 내용(스크롤 안 첫 묶음)과 되돌리기 줄의 폭을 제한한다.
        s.maxContentDp?.let { max ->
            listOf(R.id.tabHome, R.id.tabResearch, R.id.tabInfo, R.id.tabSettings).forEach { id ->
                (root.findViewById<View>(id) as? ScrollView)?.getChildAt(0)?.let { capWidth(it, dp(max)) }
            }
            root.findViewById<View>(R.id.barUndo)?.let { capByMargin(it, dp(max)) }
        }
        return dual
    }

    /** 목차 폭(세로 탭이 있는 넓은 화면). 접히는 선이 있으면 선 위치가 우선. */
    const val INDEX_DP = 240

    /**
     * 탭 하나(스크롤 안 카드 묶음)를 '목차 | 내용'으로 바꾼다. 카드는 숨기지 않고 그대로 두며, 목차를 누르면 그 카드로 스크롤한다
     * (카드 보이기/숨기기는 MainUi 가 상태에 따라 하므로 건드리지 않는다 — 목차 항목은 카드 보임을 따라간다).
     * 목차 이름: 카드의 android:tag="section:이름", 없으면 카드 안 첫 글.
     */
    private fun listDetail(root: View, container: FrameLayout, tabId: Int, contentId: Int, s: Spec) {
        val ctx = root.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val scroll = root.findViewById<ScrollView>(tabId) ?: return
        val body = scroll.getChildAt(0) as? LinearLayout ?: return
        val idx = container.indexOfChild(scroll)
        container.removeView(scroll)
        scroll.id = contentId

        // 내용 맨 위 제목(예: '설정')은 목차 위로 옮긴다.
        val title = body.getChildAt(0)?.takeIf { it is android.widget.TextView && it.tag == null }
        if (title != null) body.removeView(title)
        val cards = (0 until body.childCount).map { body.getChildAt(it) }.filter { it.tag is String && (it.tag as String).startsWith("section:") || it is LinearLayout }
        val index = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(12), dp(16))
        }
        if (title != null) index.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
        val items = cards.map { card ->
            val label = (card.tag as? String)?.removePrefix("section:") ?: firstText(card) ?: "…"
            android.widget.TextView(ctx).apply {
                text = label
                setBackgroundResource(R.drawable.bd_tab)
                setTextColor(ctx.getColorStateList(R.color.bd_tab_text))
                textSize = 17f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER_VERTICAL
                minHeight = dp(52)
                setPadding(dp(14), dp(6), dp(14), dp(10))
                isClickable = true; isFocusable = true
                contentDescription = T.r("$label 항목으로 이동", "Go to $label")
                setOnClickListener { scroll.smoothScrollTo(0, (card.top - dp(12)).coerceAtLeast(0)) }
            }.also { index.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }) }
        }
        val indexScroll = ScrollView(ctx).apply { addView(index); isVerticalScrollBarEnabled = false }
        val gap = inkLine(ctx)
        val wrap = LinearLayout(ctx).apply {
            id = tabId
            orientation = LinearLayout.HORIZONTAL
            visibility = scroll.visibility
            addView(indexScroll, LinearLayout.LayoutParams(dp(INDEX_DP), ViewGroup.LayoutParams.MATCH_PARENT))
            addView(gap, LinearLayout.LayoutParams(dp(3), ViewGroup.LayoutParams.MATCH_PARENT))
            addView(scroll, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f))
        }
        scroll.visibility = View.VISIBLE
        wrap.isSaveEnabled = false; scroll.isSaveEnabled = false
        container.addView(wrap, idx, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // 지금 보이는 카드를 목차에 표시(스크롤 따라감) + 숨겨진 카드는 목차에서도 숨김.
        fun sync() {
            var current = -1
            cards.forEachIndexed { i, c ->
                items[i].visibility = c.visibility
                if (c.visibility == View.VISIBLE && c.top - dp(40) <= scroll.scrollY) current = i
            }
            if (current < 0) current = cards.indexOfFirst { it.visibility == View.VISIBLE }
            // 맨 아래까지 내렸으면 마지막 카드
            if (!scroll.canScrollVertically(1)) current = cards.indexOfLast { it.visibility == View.VISIBLE }
            items.forEachIndexed { i, t -> t.isSelected = i == current }
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> sync() }
        body.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> body.post { sync() } }

        // 접히는 선이 있으면: 목차 = 선 왼쪽 전체, 내용 = 선 오른쪽(선 폭만큼 띄움).
        if (s.mode == Mode.HINGE_SPLIT) s.hinge?.let { h ->
            wrap.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                val loc = IntArray(2); v.getLocationInWindow(loc)
                val leftW = (h.left - loc[0]).coerceIn(dp(160), (v.width - dp(200)).coerceAtLeast(dp(160)))
                val gapW = (h.right - h.left).coerceAtLeast(dp(3))
                if (indexScroll.layoutParams.width != leftW || gap.layoutParams.width != gapW) v.post {
                    indexScroll.layoutParams = LinearLayout.LayoutParams(leftW, ViewGroup.LayoutParams.MATCH_PARENT)
                    gap.layoutParams = LinearLayout.LayoutParams(gapW, ViewGroup.LayoutParams.MATCH_PARENT)
                }
            }
        }
    }

    private fun firstText(v: View): String? = when (v) {
        is android.widget.TextView -> v.text?.toString()?.takeIf { it.isNotBlank() && it != "ⓘ" }
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { firstText(v.getChildAt(it)) }
        else -> null
    }

    private fun inkLine(ctx: android.content.Context) = View(ctx).apply {
        setBackgroundColor(ctx.getColor(R.color.bd_ink))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    /**
     * [content] 의 좌우 여백을 늘려 실제 내용 폭이 [maxPx] 를 넘지 않게 한다(가운데 정렬).
     * 부모 폭이 바뀔 때마다(창 크기 조절·창 나누기) 다시 계산한다. 원래 여백보다 줄이지는 않는다.
     */
    fun capWidth(content: View, maxPx: Int) {
        val baseL = content.paddingLeft; val baseR = content.paddingRight
        val parent = content.parent as? View ?: return
        fun update(w: Int) {
            val extra = ((w - baseL - baseR - maxPx) / 2).coerceAtLeast(0)
            if (content.paddingLeft != baseL + extra || content.paddingRight != baseR + extra) {
                content.setPadding(baseL + extra, content.paddingTop, baseR + extra, content.paddingBottom)
            }
        }
        parent.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or_, _ -> if (r - l != or_ - ol) parent.post { update(r - l) } }
        if (parent.width > 0) update(parent.width)
    }

    /** 바닥에 붙은 띠(되돌리기 줄)처럼 여백이 margin 인 뷰: 가운데로 모으고 폭을 제한한다. */
    private fun capByMargin(v: View, maxPx: Int) {
        val lp = v.layoutParams as? FrameLayout.LayoutParams ?: return
        lp.width = ViewGroup.LayoutParams.MATCH_PARENT
        val parent = v.parent as? View ?: return
        val base = lp.leftMargin
        parent.addOnLayoutChangeListener { _, l, _, r, _, ol, _, or_, _ ->
            if (r - l != or_ - ol) parent.post {
                val extra = (((r - l) - 2 * base - maxPx) / 2).coerceAtLeast(0)
                lp.leftMargin = base + extra; lp.rightMargin = base + extra
                v.layoutParams = lp
            }
        }
    }

    /**
     * 메인 외 화면(시작 안내·호흡·설문·진단): 넓은 화면에서 내용 폭을 [MAX_CONTENT_DP] 로 제한한다.
     * setContentView 다음에 부른다. 화면 루트(스크롤이면 그 안 첫 묶음)에 적용.
     */
    fun capActivity(a: Activity) {
        if (!current(a).rail) return
        val content = a.findViewById<ViewGroup>(android.R.id.content) ?: return
        val root = content.getChildAt(0) ?: return
        val target = (root as? ScrollView)?.getChildAt(0) ?: root
        capWidth(target, (MAX_CONTENT_DP * a.resources.displayMetrics.density).toInt())
    }
}
