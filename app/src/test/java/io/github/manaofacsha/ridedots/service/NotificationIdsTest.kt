package io.github.manaofacsha.ridedots.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 알림 번호(…NOTIF_ID = 숫자)는 앱 전체에서 하나씩이어야 한다.
 * 같은 번호를 쓰면 나중 알림이 앞 알림을 덮어써 사라진다(실사례: '폰을 조금 들어 보세요'와 탑승 후 질문이 둘 다 9).
 * 상수가 여러 파일·private 으로 흩어져 있어 소스를 직접 읽어 확인한다. LEGACY_ 는 옛 번호 정리용이라 뺀다.
 */
class NotificationIdsTest {
    private val src: File = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
    private val re = Regex("""const\s+val\s+((?!LEGACY_)\w*NOTIF_ID)\s*=\s*(\d+)""")

    private fun ids(): List<Pair<String, Int>> = src.walkTopDown().filter { it.isFile && it.extension == "kt" }.flatMap { f ->
        re.findAll(f.readText()).map { "${f.nameWithoutExtension}.${it.groupValues[1]}" to it.groupValues[2].toInt() }
    }.toList()

    @Test fun foundTheKnownIds() {
        val names = ids().map { it.first }
        assertTrue("알림 번호 상수를 못 찾음: $names", names.contains("QuickFeel.NOTIF_ID") && names.contains("CueService.POSTURE_NOTIF_ID"))
    }

    @Test fun everyNotificationIdIsUnique() {
        val dup = ids().groupBy { it.second }.filterValues { it.size > 1 }
        assertEquals("같은 알림 번호를 쓰는 상수", emptyMap<Int, List<Pair<String, Int>>>(), dup)
    }
}
