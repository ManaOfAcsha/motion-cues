package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import io.github.manaofacsha.ridedots.R

/**
 * 앱의 모든 확인 창(v0.3.1~). 시스템 AlertDialog 는 창 배경(테두리·그림자)을 여백으로 치지 않아
 * 버튼 글자가 카드 아래 테두리에 붙어 '처져' 보였다(회장 지적). 그래서 카드·버튼을 직접 그린다.
 * - 버튼: 취소 왼쪽 · 확인 오른쪽(노랑, 지우기처럼 되돌릴 수 없으면 분홍). 높이 56dp, 글자는 버튼 면 세로 가운데.
 * - 글자를 1.3배 넘게 키우면 버튼을 위아래로 쌓아 글자가 잘리지 않게 한다.
 * - 내용이 길면 본문만 스크롤되고 버튼은 늘 보인다.
 */
object BdDialog {
    data class Spec(
        val title: String?,
        val message: String,
        val positive: String,
        val negative: String? = null,
        /** 되돌릴 수 없는 동작(지우기 등) → 확인 버튼을 분홍으로 */
        val danger: Boolean = false,
        /** v0.10.0 긴 설명(목록·근거). 처음엔 접혀 있고 '자세히 ▸'로 펼친다 — 지우지 않고 접는다. */
        val details: String? = null,
    )

    class Views(val root: View, val positive: Button, val negative: Button)

    /** 창 없이 내용만 만든다(실제 창과 화면 캡처 테스트가 같이 쓴다). */
    fun buildView(ctx: Context, s: Spec): Views {
        val root = LayoutInflater.from(ctx).inflate(R.layout.dialog_bd, null)
        root.findViewById<TextView>(R.id.dlgTitle).apply {
            visibility = if (s.title == null) View.GONE else View.VISIBLE
            text = s.title
        }
        root.findViewById<TextView>(R.id.dlgMessage).apply {
            text = s.message
            if (s.title == null) (layoutParams as ViewGroup.MarginLayoutParams).topMargin = 0
        }
        val more = root.findViewById<Button>(R.id.dlgMore)
        val details = root.findViewById<TextView>(R.id.dlgDetails)
        if (s.details != null) {
            more.visibility = View.VISIBLE
            details.text = s.details
            Fold.bind(more, details)
        }
        val pos = root.findViewById<Button>(R.id.dlgPositive)
        val neg = root.findViewById<Button>(R.id.dlgNegative)
        pos.text = s.positive
        if (s.danger) {
            pos.setBackgroundResource(R.drawable.bd_btn_pink)
        }
        neg.text = s.negative
        neg.visibility = if (s.negative == null) View.GONE else View.VISIBLE
        if (ctx.resources.configuration.fontScale > 1.3f) stack(root, neg, pos)
        return Views(root, pos, neg)
    }

    private fun stack(root: View, neg: Button, pos: Button) {
        root.findViewById<LinearLayout>(R.id.dlgButtons).orientation = LinearLayout.VERTICAL
        val gap = root.resources.getDimensionPixelSize(R.dimen.bd_space_m)
        neg.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        pos.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            if (neg.visibility == View.VISIBLE) topMargin = gap
        }
    }

    /**
     * @param onNegative 취소 버튼
     * @param onCancel 뒤로 가기·바깥 누름(없으면 [onNegative] 와 같게)
     * @param onDismiss 어떻게 닫히든 마지막에 한 번
     */
    fun show(
        a: Activity, s: Spec,
        onPositive: () -> Unit = {},
        onNegative: () -> Unit = {},
        onCancel: (() -> Unit)? = null,
        onDismiss: (() -> Unit)? = null,
    ): Dialog? {
        if (a.isFinishing || a.isDestroyed) return null
        val d = Dialog(a, R.style.Bd_DialogWindow)
        val v = buildView(d.context, s)
        d.setContentView(v.root)
        s.title?.let { d.setTitle(it) } // TalkBack 이 창 제목을 먼저 읽게
        v.positive.setOnClickListener { d.dismiss(); onPositive() }
        v.negative.setOnClickListener { d.dismiss(); onNegative() }
        d.setOnCancelListener { (onCancel ?: onNegative)() }
        if (onDismiss != null) d.setOnDismissListener { onDismiss() }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return d
    }

    /** 여러 개 중 하나 고르기(버튼을 세로로 쌓는다). 취소는 맨 아래. */
    fun choose(a: Activity, title: String, options: List<String>, onPick: (Int) -> Unit): Dialog? {
        if (a.isFinishing || a.isDestroyed) return null
        val d = Dialog(a, R.style.Bd_DialogWindow)
        val v = buildView(d.context, Spec(title, T.r("다음부터 비슷한 흔들림을 기억해요.", "RideDots will remember similar motion next time."), "", T.r("취소", "Cancel")))
        val row = v.root.findViewById<LinearLayout>(R.id.dlgButtons)
        row.orientation = LinearLayout.VERTICAL
        row.removeView(v.positive)
        val gap = v.root.resources.getDimensionPixelSize(R.dimen.bd_space_s)
        options.forEachIndexed { i, label ->
            val b = Button(d.context, null, 0, R.style.Bd_Button_Yellow).apply {
                text = label
                setOnClickListener { d.dismiss(); onPick(i) }
            }
            row.addView(b, i, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = gap })
        }
        v.negative.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.setContentView(v.root)
        d.setTitle(title)
        v.negative.setOnClickListener { d.dismiss() }
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        return d
    }
}
