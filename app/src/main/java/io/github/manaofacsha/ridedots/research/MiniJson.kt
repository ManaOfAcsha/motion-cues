package io.github.manaofacsha.ridedots.research

/**
 * 아주 작은 JSON 읽기·쓰기(연구 전송·대기열 파일용). 안드로이드 org.json 은 JVM 단위 테스트에서 동작하지 않아 직접 둔다.
 * 다루는 값: null, Boolean, Long(정수), Double, String, List<Any?>, Map<String, Any?>.
 */
object MiniJson {
    fun write(v: Any?): String = StringBuilder().also { w(it, v) }.toString()

    private fun w(sb: StringBuilder, v: Any?) {
        when (v) {
            null -> sb.append("null")
            is Boolean -> sb.append(v)
            is Int, is Long -> sb.append(v.toString())
            is Float -> w(sb, v.toDouble())
            is Double -> {
                require(v.isFinite()) { "JSON 숫자는 유한해야 함" }
                sb.append(if (v == Math.floor(v) && kotlin.math.abs(v) < 1e15) "%.1f".format(java.util.Locale.US, v) else v.toString())
            }
            is String -> str(sb, v)
            is Map<*, *> -> {
                sb.append('{')
                var first = true
                for ((k, x) in v) {
                    if (!first) sb.append(',')
                    first = false
                    str(sb, k.toString()); sb.append(':'); w(sb, x)
                }
                sb.append('}')
            }
            is List<*> -> {
                sb.append('[')
                v.forEachIndexed { i, x -> if (i > 0) sb.append(','); w(sb, x) }
                sb.append(']')
            }
            else -> str(sb, v.toString())
        }
    }

    private fun str(sb: StringBuilder, s: String) {
        sb.append('"')
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c < ' ') sb.append("\\u%04x".format(c.code)) else sb.append(c)
        }
        sb.append('"')
    }

    fun parse(s: String): Any? = P(s).run { val v = value(); ws(); if (i != s.length) err("남는 글자"); v }

    @Suppress("UNCHECKED_CAST")
    fun obj(s: String): Map<String, Any?> = parse(s) as? Map<String, Any?> ?: throw IllegalArgumentException("객체가 아님")

    private class P(val s: String) {
        var i = 0
        fun err(m: String): Nothing = throw IllegalArgumentException("JSON 오류($i): $m")
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            if (i >= s.length) err("끝남")
            return when (val c = s[i]) {
                '{' -> { i++; val m = LinkedHashMap<String, Any?>(); ws()
                    if (s.getOrNull(i) == '}') { i++; return m }
                    while (true) {
                        ws(); if (s.getOrNull(i) != '"') err("키")
                        val k = string(); ws(); if (s.getOrNull(i) != ':') err(":"); i++
                        m[k] = value(); ws()
                        when (s.getOrNull(i)) { ',' -> i++; '}' -> { i++; return m }; else -> err(", 또는 }") }
                    }
                    @Suppress("UNREACHABLE_CODE") m
                }
                '[' -> { i++; val l = ArrayList<Any?>(); ws()
                    if (s.getOrNull(i) == ']') { i++; return l }
                    while (true) {
                        l += value(); ws()
                        when (s.getOrNull(i)) { ',' -> i++; ']' -> { i++; return l }; else -> err(", 또는 ]") }
                    }
                    @Suppress("UNREACHABLE_CODE") l
                }
                '"' -> string()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) number() else err("알 수 없는 글자 '$c'")
            }
        }
        fun lit(w: String, v: Any?): Any? { if (!s.startsWith(w, i)) err(w); i += w.length; return v }
        fun number(): Any {
            val st = i
            if (s[i] == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] in ".eE+-")) i++
            val t = s.substring(st, i)
            return if (t.any { it in ".eE" }) t.toDoubleOrNull() ?: err("숫자") else t.toLongOrNull() ?: t.toDoubleOrNull() ?: err("숫자")
        }
        fun string(): String {
            i++
            val sb = StringBuilder()
            while (true) {
                if (i >= s.length) err("문자열 끝 없음")
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s.getOrNull(i++) ?: err("이스케이프")
                        when (e) {
                            'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t')
                            'b' -> sb.append('\b'); 'f' -> sb.append('\u000c')
                            'u' -> { if (i + 4 > s.length) err("\\u"); sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
    }
}
