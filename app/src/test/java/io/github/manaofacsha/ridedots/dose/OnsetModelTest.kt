package io.github.manaofacsha.ridedots.dose

import io.github.manaofacsha.ridedots.i18n.T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class OnsetModelTest {
    // 글 확인은 한국어 기준(기기 언어와 상관없이)
    init { T.override = "ko" }

    private var seq = 0
    private fun r(dose: Double, onset: Double? = null, sec: Double = 1800.0, warned: Double? = null, onsetSec: Double? = onset?.let { 1200.0 }) =
        OnsetModel.Ride("r${seq++}", 1_700_000_000_000L + seq, sec, dose, onset, onsetSec, null, warned)

    @Test fun kmWithoutCensoringIsPlainQuantile() {
        val ev = listOf(1.0, 2.0, 3.0, 4.0).map { it to true }
        assertEquals(1.0, OnsetModel.kmQuantile(ev, 0.25)!!, 0.0)
        assertEquals(2.0, OnsetModel.kmQuantile(ev, 0.5)!!, 0.0)
    }

    @Test fun censoredRidesRaiseTheEstimate() {
        // 시작점 2,4,6 + '8 까지 괜찮았던' 탑승 3번: 중도절단을 빼면 중앙값 4, 넣으면 더 커진다
        val ev = listOf(2.0 to true, 4.0 to true, 6.0 to true, 8.0 to false, 8.0 to false, 8.0 to false)
        val withCensor = OnsetModel.kmQuantile(ev, 0.5)
        assertEquals(6.0, withCensor!!, 0.0)
        // 대부분 괜찮았으면 중앙값에 못 미칠 수 있다
        val mostlyFine = listOf(5.0 to true) + List(9) { 10.0 to false }
        assertNull(OnsetModel.kmQuantile(mostlyFine, 0.5))
    }

    @Test fun notReadyBeforeThreeOnsets() {
        val p = OnsetModel.profile(listOf(r(5.0, 3.0), r(6.0, 4.0), r(8.0)))
        assertFalse(p.ready)
        assertNull(p.warnDose)
        assertTrue(OnsetModel.headline(p).contains("2/3"))
    }

    @Test fun readyProfileWarnsBeforeEarlyOnset() {
        val p = OnsetModel.profile(listOf(r(6.0, 3.0), r(7.0, 4.0), r(9.0, 5.0), r(10.0, 6.0), r(4.0)))
        assertTrue(p.ready)
        assertEquals(4, p.onsets)
        assertEquals(4.0, p.early!!, 0.0) // 5번 중 첫 불편(3)은 S=0.8 → 아직 25% 미만, 두 번째(4)에서 S=0.6
        assertEquals(4.0 * OnsetModel.WARN_FRACTION, p.warnDose!!, 1e-9)
        assertTrue(p.typical!! >= p.early!!)
    }

    @Test fun shortRidesWithoutOnsetIgnored() {
        // 1분짜리 '괜찮음' 은 정보가 없다(노출량이 작아 시작점을 끌어내리지도 올리지도 않게 뺀다)
        val p = OnsetModel.profile(listOf(r(0.3, sec = 60.0), r(5.0, 3.0), r(5.0, 3.5), r(6.0, 4.0)))
        assertEquals(3, p.ridesUsed)
    }

    @Test fun warnedThenOnsetCounted() {
        val p = OnsetModel.profile(listOf(
            r(6.0, 3.0, warned = 900.0), // 알림 900초, 불편 1200초 → 알림 뒤 불편
            r(7.0, warned = 900.0),       // 알림 뒤 끝까지 괜찮음
            r(5.0, 4.0), r(6.0, 5.0),
        ))
        assertEquals(2, p.warned)
        assertEquals(1, p.warnedThenOnset)
    }

    @Test fun gaugeText() {
        val learning = OnsetModel.profile(emptyList())
        assertTrue(OnsetModel.gaugeText(1.23, learning, null).contains("학습 중"))
        val p = OnsetModel.profile(listOf(r(6.0, 4.0), r(7.0, 4.0), r(9.0, 4.0)))
        val t = OnsetModel.gaugeText(2.0, p, 300.0)
        assertTrue(t, t.startsWith("멀미 게이지 50%"))
        assertTrue(t, t.contains("5분"))
    }

    @Test fun historyRoundTrip() {
        val f = File(Files.createTempDirectory("rd").toFile(), DoseHistory.FILE_NAME)
        val h = DoseHistory(f)
        h.append(r(5.5, 3.25, warned = 600.0))
        h.append(r(2.0))
        val rows = h.read()
        assertEquals(2, rows.size)
        assertEquals(3.25, rows[0].onsetDose!!, 1e-4)
        assertEquals(600.0, rows[0].warnedSec!!, 0.5)
        assertNull(rows[1].onsetDose)
        // 같은 id 는 덮어쓴다(중간 저장 → 최종 저장)
        h.append(rows[1].copy(dose = 3.0))
        assertEquals(2, h.read().size)
        assertEquals(3.0, h.read().last().dose, 1e-4)
    }
}
