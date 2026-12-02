package io.github.manaofacsha.ridedots.shots

import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import java.io.File

/**
 * 화면별 '보이는 글자 수'(공백 제외)를 센다 — docs/UX.md '글 줄이기' 전후 표의 근거.
 * first = 첫 화면(스크롤 없이 보이는 영역) 안의 글자, total = 스크롤해야 보이는 것까지 전부.
 * 결과: app/build/charcount.tsv (이름 · first · total)
 */
object CharCount {
    fun record(name: String, root: View) {
        val h = root.height.takeIf { it > 0 } ?: Int.MAX_VALUE
        var first = 0; var total = 0
        fun walk(v: View, top: Int) {
            if (v.visibility != View.VISIBLE) return
            val y = top + v.top
            if (v is TextView) {
                val n = v.text?.count { !it.isWhitespace() } ?: 0
                total += n
                if (y < h) first += n
            }
            if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), y - v.scrollY)
        }
        walk(root, -root.top)
        File("build").mkdirs()
        File("build/charcount.tsv").appendText("$name\t$first\t$total\n")
    }
}
