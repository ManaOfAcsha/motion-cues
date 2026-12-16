package io.github.manaofacsha.ridedots.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 2026-12-16 전 세계 출시: 기본(res/values)=영어, res/values-ko=한국어.
 * 어느 언어 폴더든 기본과 키가 하나라도 다르면 그 문장만 다른 언어로 튀어나온다(예: 일본어 폰에 한국어 한 줄) → 여기서 막는다.
 * translatable="false" 는 기본에만 둔다. locales_config.xml 에 적힌 언어 = 실제로 들어 있는 values-* 언어 폴더(+기본 en)인지도 본다.
 */
class TranslationKeysTest {
    private val res: File = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private val nameRe = Regex("""<(string|plurals|string-array)\s+name="([^"]+)"([^>]*)>""")

    /** 폴더 안 strings*.xml·styles.xml 의 번역 대상 키(translatable="false" 제외) */
    private fun keys(dir: File, translatableOnly: Boolean = true): Set<String> =
        (dir.listFiles { f -> f.name.endsWith(".xml") } ?: emptyArray()).flatMap { f ->
            nameRe.findAll(f.readText()).filter { !translatableOnly || !it.groupValues[3].contains("translatable=\"false\"") }
                .map { it.groupValues[2] }.toList()
        }.toSet()

    /** 문자열이 들어 있는 언어 폴더(values-ko, values-ja ...). values-night·values-v27 같은 한정자 폴더는 뺀다. */
    private fun localeDirs(): List<File> = res.listFiles { f ->
        f.isDirectory && Regex("""values-[a-z]{2}(-r[A-Z]{2})?""").matches(f.name) && keys(f).isNotEmpty()
    }!!.sortedBy { it.name }

    @Test fun everyLocaleHasEveryKey() {
        val base = keys(File(res, "values"))
        assertTrue("기본(영어) 문자열이 비어 있음", base.size > 100)
        val dirs = localeDirs()
        assertTrue("한국어(values-ko)가 없음", dirs.any { it.name == "values-ko" })
        for (d in dirs) {
            val k = keys(d)
            assertEquals("${d.name} 에 빠진 키", emptySet<String>(), base - k)
            assertEquals("${d.name} 에만 있는 키(기본에 없음 → 다른 언어에서 앱이 죽음)", emptySet<String>(), k - base)
        }
    }

    @Test fun nonTranslatableOnlyInDefault() {
        for (d in localeDirs()) {
            val all = keys(d, translatableOnly = false)
            assertEquals("${d.name} 에 번역하지 않는 키가 들어 있음", all, keys(d))
        }
    }

    @Test fun localesConfigMatchesShippedResources() {
        val cfg = File(res, "xml/locales_config.xml").readText()
        val listed = Regex("""<locale\s+android:name="([^"]+)"""").findAll(cfg).map { it.groupValues[1] }.toSet()
        val shipped = localeDirs().map { it.name.removePrefix("values-").replace("-r", "-") }.toSet() + "en"
        assertEquals("locales_config.xml 과 실제 언어 폴더가 다름", shipped, listed)
    }
}
