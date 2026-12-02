package io.github.manaofacsha.ridedots.shots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import io.github.manaofacsha.ridedots.R
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * 자동 대비 감사(v0.11.0, 회장 제보 "글자가 안 보이거나 너무 튄다").
 *
 * 캡처와 같은 뷰를 **실제로 그려서**(layoutlib 비트맵) 각 글자·아이콘의 전경색과 **바로 뒤 실제 배경 픽셀**을 비교한다.
 *  - 그림 A: 전부 그림
 *  - 그림 C: 글자만 투명(아이콘·배경은 그대로)  → A 와 다른 픽셀 = 글자 픽셀, 그 자리의 C 색 = 글자 뒤 배경
 *  - 그림 B: 글자 + 아이콘(ImageView·글자 옆 아이콘) 투명 → C 와 다른 픽셀 = 아이콘 픽셀, 그 자리의 B 색 = 아이콘 뒤 배경
 * 글자색은 TextView 의 지금 상태 색(눌림·비활성·선택 반영) × 조상 투명도로 계산하고, 배경은 글자 픽셀 자리 배경 중
 * **가장 대비가 나쁜 색(면적 10% 이상)** 을 쓴다. 아이콘 전경은 아이콘 픽셀 중 가장 많이 나온 불투명 색.
 *
 * 기준(WCAG 2.2 AA): 글 4.5:1, 큰 글(18.66dp 굵게 / 24dp 이상) 3:1, 아이콘(뜻이 있는 그림) 3:1.
 * 스크롤 밖 내용까지 보려고 높이를 제한 없이(UNSPECIFIED) 다시 재서 그린다.
 * 결과: app/build/contrast.tsv (화면 · 요소 · 글 · 전경 · 배경 · 대비 · 기준 · 통과)
 */
object ContrastAudit {
    data class Issue(val screen: String, val what: String, val text: String, val fg: Int, val bg: Int, val ratio: Double, val need: Double) {
        override fun toString() = "%s | %s \"%s\" fg=#%06X bg=#%06X %.2f:1 < %.1f".format(screen, what, text, fg and 0xFFFFFF, bg and 0xFFFFFF, ratio, need)
    }

    /** 감사에서 뺄 뷰(다른 앱 흉내 화면처럼 앱 디자인이 아닌 것) */
    const val SKIP_TAG = "contrast-skip"

    fun lum(c: Int): Double {
        fun ch(v: Int): Double { val s = v / 255.0; return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
        return 0.2126 * ch(Color.red(c)) + 0.7152 * ch(Color.green(c)) + 0.0722 * ch(Color.blue(c))
    }
    fun ratio(a: Int, b: Int): Double { val la = lum(a); val lb = lum(b); return (max(la, lb) + 0.05) / (min(la, lb) + 0.05) }
    /** fg(알파 포함)를 불투명 bg 위에 얹은 색 */
    fun over(fg: Int, bg: Int, extraAlpha: Float = 1f): Int {
        val a = Color.alpha(fg) / 255f * extraAlpha
        fun mix(f: Int, b: Int) = (f * a + b * (1 - a)).toInt().coerceIn(0, 255)
        return Color.rgb(mix(Color.red(fg), Color.red(bg)), mix(Color.green(fg), Color.green(bg)), mix(Color.blue(fg), Color.blue(bg)))
    }

    /** 강제 다크(HWUI ForceDark) 흉내: 배경(채우기)은 밝으면 어둡게, 전경(글자·아이콘)은 어두우면 밝게 — CIELAB L 반전 */
    object ForceDark {
        private fun toLab(c: Int): DoubleArray {
            fun lin(v: Int): Double { val s = v / 255.0; return if (s <= 0.04045) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4) }
            val r = lin(Color.red(c)); val g = lin(Color.green(c)); val b = lin(Color.blue(c))
            val x = (0.4124 * r + 0.3576 * g + 0.1805 * b) / 0.95047
            val y = 0.2126 * r + 0.7152 * g + 0.0722 * b
            val z = (0.0193 * r + 0.1192 * g + 0.9505 * b) / 1.08883
            fun f(t: Double) = if (t > 216.0 / 24389) Math.cbrt(t) else (24389.0 / 27 * t + 16) / 116
            return doubleArrayOf(116 * f(y) - 16, 500 * (f(x) - f(y)), 200 * (f(y) - f(z)))
        }
        private fun fromLab(l: Double, a: Double, bb: Double): Int {
            val fy = (l + 16) / 116; val fx = fy + a / 500; val fz = fy - bb / 200
            fun inv(t: Double) = if (t * t * t > 216.0 / 24389) t * t * t else (116 * t - 16) / (24389.0 / 27)
            val x = inv(fx) * 0.95047; val y = inv(fy); val z = inv(fz) * 1.08883
            fun gam(v: Double): Int { val c = v.coerceIn(0.0, 1.0); return ((if (c <= 0.0031308) 12.92 * c else 1.055 * c.pow(1 / 2.4) - 0.055) * 255 + 0.5).toInt().coerceIn(0, 255) }
            return Color.rgb(gam(3.2406 * x - 1.5372 * y - 0.4986 * z), gam(-0.9689 * x + 1.8758 * y + 0.0415 * z), gam(0.0557 * x - 0.2040 * y + 1.0570 * z))
        }
        fun background(c: Int): Int { val l = toLab(c); return if (l[0] < 50) c else fromLab(100 - l[0], l[1], l[2]) }
        fun foreground(c: Int): Int { val l = toLab(c); return if (l[0] >= 50) c else fromLab(100 - l[0], l[1], l[2]) }
    }

    private fun render(root: View): Bitmap {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(root.context.getColor(io.github.manaofacsha.ridedots.R.color.bd_bg))
        root.draw(cv)
        return bmp
    }

    private fun walk(v: View, f: (View) -> Unit) {
        f(v); if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), f)
    }
    private fun shown(v: View, root: View): Boolean {
        var p: View? = v
        while (p != null) {
            if (p.visibility != View.VISIBLE || p.tag == SKIP_TAG) return false
            if (p === root) return true
            p = p.parent as? View
        }
        return true
    }
    private fun alphaChain(v: View, root: View): Float {
        var a = 1f; var p: View? = v
        while (p != null) { a *= p.alpha; if (p === root) break; p = p.parent as? View }
        return a
    }
    /** root 좌표계에서의 사각형(스크롤·이동 반영) */
    private fun rectIn(v: View, root: View): IntArray {
        var x = 0f; var y = 0f; var p: View? = v
        while (p != null && p !== root) {
            x += p.left + p.translationX; y += p.top + p.translationY
            val par = p.parent as? View ?: break
            x -= par.scrollX; y -= par.scrollY
            p = par
        }
        return intArrayOf(x.toInt(), y.toInt(), x.toInt() + v.width, y.toInt() + v.height)
    }

    /**
     * [root] 를 감사한다. [simulateForceDark] 면 배경·전경 색을 강제 다크 규칙으로 바꿔 계산(실제 앱은 forceDarkAllowed=false 로 막음).
     */
    fun audit(screen: String, root: View, widthPx: Int, simulateForceDark: Boolean = false): List<Issue> {
        // 스크롤 밖까지: 너비 고정 · 높이 제한 없음
        root.measure(View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        root.layout(0, 0, root.measuredWidth, min(root.measuredHeight, 20000))
        lastTexts.clear()
        val texts = ArrayList<TextView>(); val images = ArrayList<ImageView>()
        walk(root) { v -> if (shown(v, root)) { if (v is TextView) texts += v; if (v is ImageView) images += v } }

        val a = render(root)
        // C: 글자 투명
        val saved = texts.map { it to it.textColors }
        val savedHint = texts.map { it.hintTextColors }
        texts.forEach { it.setTextColor(Color.TRANSPARENT); it.setHintTextColor(Color.TRANSPARENT) }
        val c = render(root)
        // B: 아이콘도 투명
        val compAlpha = ArrayList<Pair<Drawable, Int>>()
        texts.forEach { t -> (t.compoundDrawablesRelative + t.compoundDrawables).filterNotNull().distinct().forEach { d -> compAlpha += d to d.alpha; d.alpha = 0 } }
        val imgAlpha = images.map { it to it.imageAlpha }
        images.forEach { it.imageAlpha = 0 }
        val b = render(root)
        compAlpha.forEach { (d, al) -> d.alpha = al }
        imgAlpha.forEach { (i, al) -> i.imageAlpha = al }
        saved.forEach { (t, cs) -> t.setTextColor(cs) }
        texts.forEachIndexed { i, t -> savedHint[i]?.let { t.setHintTextColor(it) } }

        // 글자 검사 동안은 그림 C 상태(글자 전부 투명)로 두고, 끝나면 되돌린다
        val saved2 = HashMap<TextView, android.content.res.ColorStateList>()
        texts.forEach { saved2[it] = it.textColors; it.setTextColor(Color.TRANSPARENT) }
        val d = root.resources.displayMetrics.density
        val out = ArrayList<Issue>()
        val rows = StringBuilder()
        fun px(bmp: Bitmap, x: Int, y: Int) = bmp.getPixel(x, y) or 0xFF000000.toInt()
        fun bgF(col: Int) = if (simulateForceDark) ForceDark.background(col) else col
        fun fgF(col: Int) = if (simulateForceDark) ForceDark.foreground(col) else col

        for (t in texts) {
            val s = t.text?.toString().orEmpty().ifBlank { t.hint?.toString().orEmpty() }
            if (s.isBlank()) continue
            val r = rectIn(t, root)
            val x0 = max(0, r[0] + t.totalPaddingLeft); val x1 = min(a.width, r[2] - t.totalPaddingRight)
            val y0 = max(0, r[1] + t.totalPaddingTop); val y1 = min(a.height, r[3] - t.totalPaddingBottom)
            if (x1 <= x0 || y1 <= y0) continue
            val hist = HashMap<Int, Int>(); var n = 0
            // 다른 글자와 겹치면(떠 있는 되돌리기 줄 등) 이 글자만 자홍으로 그려 정확한 글자 픽셀을 얻는다
            val overlaps = texts.any { o -> o !== t && rectIn(o, root).let { q -> q[0] < x1 && q[2] > x0 && q[1] < y1 && q[3] > y0 } }
            val ref = if (overlaps) {
                t.setTextColor(Color.MAGENTA); val pr = render(root); t.setTextColor(Color.TRANSPARENT)
                pr
            } else a
            for (y in y0 until y1) for (x in x0 until x1) {
                if (ref.getPixel(x, y) != c.getPixel(x, y)) { val k = px(c, x, y); hist[k] = (hist[k] ?: 0) + 1; n++ }
            }
            if (ref !== a) ref.recycle()
            if (n == 0) {
                // 글자 픽셀이 하나도 없다: ① 배경과 같은 색이라 안 보임(실패로 잡아야 함) ② 다른 뷰(되돌리기 줄 등)에 가려짐(검사 제외)
                t.setTextColor(Color.MAGENTA); val probe = render(root); t.setTextColor(Color.TRANSPARENT)
                var seen = false
                loop@ for (y in y0 until y1) for (x in x0 until x1) if (probe.getPixel(x, y) != c.getPixel(x, y)) { seen = true; break@loop }
                probe.recycle()
                if (!seen) continue
                for (y in y0 until y1 step 2) for (x in x0 until x1 step 2) { val k = px(c, x, y); hist[k] = (hist[k] ?: 0) + 1; n++ }
            }
            val raw = if (t.text.isNullOrBlank()) t.currentHintTextColor else saved2[t]!!.getColorForState(t.drawableState, saved2[t]!!.defaultColor)
            val al = alphaChain(t, root)
            val big = t.textSize / d >= 24f || (t.textSize / d >= 18.66f && (t.typeface?.isBold == true || t.paint.isFakeBoldText))
            val need = if (big) 3.0 else 4.5
            var worst = Double.MAX_VALUE; var wBg = 0; var wFg = 0
            for ((col, cnt) in hist) {
                if (cnt < n * 0.10) continue
                val bg = bgF(col); val fg = fgF(over(raw, col, al))
                val rr = ratio(fg, bg)
                if (rr < worst) { worst = rr; wBg = bg; wFg = fg }
            }
            if (worst == Double.MAX_VALUE) continue
            val name = "${t.javaClass.simpleName}#${idName(t)}${stateName(t)}"
            rows.append(row(screen, name, s, wFg, wBg, worst, need))
            lastTexts += Measured(t, name, worst, need)
            if (worst < need) out += Issue(screen, name, s.take(30).replace('\n', ' '), wFg, wBg, worst, need)
        }

        saved2.forEach { (t, cs) -> t.setTextColor(cs) }

        // 아이콘: ImageView + 글자 옆 아이콘(compound drawable, 색조 빠짐·하드코딩 흰/검 아이콘을 잡는다)
        val iconViews = images.filter { it.drawable != null } + texts.filter { t -> t.compoundDrawables.any { it != null } }
        for (iv in iconViews) {
            val r = rectIn(iv, root)
            val x0 = max(0, r[0]); val x1 = min(a.width, r[2]); val y0 = max(0, r[1]); val y1 = min(a.height, r[3])
            val fgH = HashMap<Int, Int>(); val bgH = HashMap<Int, Int>(); var n = 0
            for (y in y0 until y1) for (x in x0 until x1) {
                val ca = c.getPixel(x, y); val cb = b.getPixel(x, y)
                if (ca != cb) { n++; fgH.merge(px(c, x, y), 1, Int::plus); bgH.merge(px(b, x, y), 1, Int::plus) }
            }
            if (n < 20) continue
            // 그림(삽화)은 여러 색이라, 아이콘 픽셀의 10% 이상을 차지하는 색 중 대비가 가장 좋은 것(보통 테두리)으로 본다
            val bg = bgF(bgH.maxBy { it.value }.key)
            val fg = fgH.filter { it.value >= n * 0.10 }.keys.map { fgF(it) }.maxByOrNull { ratio(it, bg) } ?: fgF(fgH.maxBy { it.value }.key)
            val rr = ratio(fg, bg)
            val name = "${iv.javaClass.simpleName}#${idName(iv)}(아이콘)"
            rows.append(row(screen, name, "(아이콘)", fg, bg, rr, 3.0))
            if (rr < 3.0) out += Issue(screen, name, "(아이콘)", fg, bg, rr, 3.0)
        }
        val res = root.resources
        val accents = listOf(R.color.bd_yellow, R.color.bd_pink, R.color.bd_sky, R.color.bd_lime).map { root.context.getColor(it) or 0xFF000000.toInt() }.toSet()
        var acc = 0L; val total = b.width.toLong() * b.height
        for (y in 0 until b.height step 2) for (x in 0 until b.width step 2) if ((b.getPixel(x, y) or 0xFF000000.toInt()) in accents) acc++
        lastAccentShare = acc * 4.0 / total
        rows.append(row(screen, "(강조색 원색 면적)", "%.1f%%".format(lastAccentShare * 100), 0, 0, lastAccentShare * 100, 0.0))
        File("build").mkdirs()
        File("build/contrast.tsv").appendText(rows.toString())
        a.recycle(); b.recycle(); c.recycle()
        return out
    }

    private fun hex(c: Int) = "#%06X".format(c and 0xFFFFFF)
    private fun row(screen: String, name: String, text: String, fg: Int, bg: Int, r: Double, need: Double) =
        listOf(screen, name, text.take(30).replace('\n', ' ').replace('\t', ' '), hex(fg), hex(bg), "%.2f".format(r), "%.1f".format(need), (r >= need).toString())
            .joinToString("\t") + "\n"

    /** 마지막 audit 에서 실제로 잰 글자(뷰 · 이름 · 대비 · 기준). '이 위젯을 정말 쟀나'를 테스트가 확인하는 데 쓴다(v0.11.2) */
    data class Measured(val view: TextView, val name: String, val ratio: Double, val need: Double)
    val lastTexts = ArrayList<Measured>()

    /** 강조색 원색 면적 비율(밝은·다크 각자 테마 값). '너무 튄다' 회귀 방지용 */
    var lastAccentShare = 0.0
        private set

    private fun idName(v: View) = if (v.id == View.NO_ID) "-" else try { v.resources.getResourceEntryName(v.id) } catch (e: Exception) { v.id.toString() }
    private fun stateName(v: View) = buildString {
        if (!v.isEnabled) append("[비활성]")
        if (v.isPressed) append("[눌림]")
        if (v.isSelected) append("[선택]")
        if ((v as? android.widget.Checkable)?.isChecked == true) append("[체크]")
    }
}
