package io.github.manaofacsha.ridedots.ui

import io.github.manaofacsha.ridedots.i18n.T
import android.app.Activity
import android.os.Build
import android.view.View
import android.widget.TextView

/**
 * v0.10.0 '글 줄이기' 공용 도구(docs/UX.md §11).
 * - [bind]: "자세히 ▸" 글자 버튼으로 긴 설명을 접고 펼친다(기본 접힘). 한계·근거 문장은 지우지 않고 여기로 옮긴다.
 * - [info]: 작은 ⓘ 버튼 → 설명 창(면책·추정 근거처럼 '한 번 읽으면 되는' 글).
 */
object Fold {
    val MORE: String get() = T.r("자세히 ▸", "More ▸")
    val LESS: String get() = T.r("접기 ▴", "Less ▴")

    /** [toggle] 을 누르면 [target] 을 펼치고/접는다. 처음엔 접힘. TalkBack: '펼침/접힘' 상태를 읽는다. */
    fun bind(toggle: TextView, target: View, open: Boolean = false) {
        fun apply(o: Boolean) {
            target.visibility = if (o) View.VISIBLE else View.GONE
            toggle.text = if (o) LESS else MORE
            if (Build.VERSION.SDK_INT >= 30) toggle.stateDescription = if (o) T.r("펼쳐짐", "Expanded") else T.r("접혀 있음", "Collapsed")
        }
        apply(open)
        toggle.setOnClickListener { apply(target.visibility != View.VISIBLE) }
    }

    /** ⓘ 버튼: 누르면 제목+설명 창. 화면엔 'ⓘ' 한 글자, 낭독은 "<제목> 설명". */
    fun info(button: View, title: String, message: () -> String) {
        button.contentDescription = T.r("$title 설명", "About $title")
        button.setOnClickListener {
            val a = button.context as? Activity ?: return@setOnClickListener
            BdDialog.show(a, BdDialog.Spec(title, message(), T.r("확인", "OK")))
        }
    }
}
