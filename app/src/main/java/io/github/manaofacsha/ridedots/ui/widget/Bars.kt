package io.github.manaofacsha.ridedots.ui.widget

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.manaofacsha.ridedots.R

/**
 * v0.10.0 숫자를 글 대신 막대로(docs/UX.md §11 원칙 2). 한 줄 = [라벨][■■■■□□□][값].
 * 색만으로 뜻을 전하지 않게 값 글자를 늘 함께 쓴다. 낭독: "라벨, 값" (막대 그림은 읽지 않음).
 * 안드로이드 뷰만 써서 글자 크기·다크 모드를 그대로 따른다.
 */
object Bars {
    /** fraction 0..1, color = 채움색(@color 리소스), strong = 두껍게(1등·선택된 것) */
    data class Bar(val label: String, val fraction: Double, val value: String, val color: Int = R.color.bd_yellow, val strong: Boolean = false,
                   val desc: String? = null)

    fun fill(box: LinearLayout, bars: List<Bar>, labelWidthDp: Int = 92) {
        box.removeAllViews()
        box.orientation = LinearLayout.VERTICAL
        val c = box.context
        val dp = c.resources.displayMetrics.density
        bars.forEachIndexed { i, b ->
            val row = LinearLayout(c).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (32 * dp).toInt()
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                isFocusable = true
                contentDescription = b.desc ?: "${b.label}, ${b.value}"
            }
            val label = text(c, b.label, b.strong).apply {
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                // 글자를 키우면 라벨이 길어지므로 최소 폭만 정하고 줄바꿈 허용
                minWidth = (labelWidthDp * dp).toInt()
                maxWidth = (labelWidthDp * 1.6f * dp).toInt()
            }
            row.addView(label, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            row.addView(track(c, b, dp), LinearLayout.LayoutParams(0, ((if (b.strong) 20 else 16) * dp).toInt(), 1f).apply {
                marginStart = (8 * dp).toInt(); marginEnd = (8 * dp).toInt()
            })
            row.addView(text(c, b.value, true).apply { importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO })
            box.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                if (i > 0) topMargin = (4 * dp).toInt()
            })
        }
    }

    private fun text(c: Context, s: String, bold: Boolean) = TextView(c).apply {
        text = s
        setTextColor(c.getColor(R.color.bd_ink))
        setTextSize(TypedValue.COMPLEX_UNIT_PX, c.resources.getDimension(R.dimen.bd_text_body))
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }

    /** 테두리 상자 안에 비율만큼 채운 막대 */
    private fun track(c: Context, b: Bar, dp: Float): View {
        val stroke = (2 * dp).toInt()
        val frame = LinearLayout(c).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(c.getColor(R.color.bd_surface)); setStroke(stroke, c.getColor(R.color.bd_ink)); cornerRadius = 3 * dp
            }
            setPadding(stroke, stroke, stroke, stroke)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val f = b.fraction.coerceIn(0.0, 1.0).toFloat()
        frame.addView(View(c).apply { setBackgroundColor(c.getColor(b.color)) },
            LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, f))
        frame.addView(View(c), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f - f))
        return frame
    }
}
