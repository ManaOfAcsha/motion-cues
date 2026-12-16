package io.github.manaofacsha.ridedots.research

import io.github.manaofacsha.ridedots.motion.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.util.TimeZone

/** v0.17.0 주행 기록 파일 형식·보관 개수·이름 검사(공유 시 다른 파일로 새지 않게). */
class RideRecorderTest {
    private val seoul = TimeZone.getTimeZone("Asia/Seoul")

    @Test fun writesHeaderAndRows_cappedAt50Hz_replayCompatible() {
        val dir = Files.createTempDirectory("rides").toFile()
        val r = RideRecorder(dir)
        val epoch = 1_797_465_600_000L // 2026-12-17 00:00 UTC = 09:00 KST
        val f = r.start(1000L, epoch, seoul)
        assertNotNull(f)
        assertTrue(RideRecorder.NAME_RE.matches(f!!.name))
        assertEquals("ride_20261217_090000.csv", f.name)
        r.onGyro(0.1f, 0.2f, 0.3f); r.onLight(1234.5f); r.onProximity(false)
        // 10ms 간격 100개 → 50 Hz 상한이면 약 50줄
        for (i in 0 until 100) r.onAccel(1000L + i * 10, epoch + i * 10, Vec3(1f, 2f, 3f), Vec3(0f, 9.81f, 0f), 0)
        r.stop()
        val lines = f.readLines()
        assertTrue(lines[0].startsWith("# RideDots ride recording v1"))
        assertTrue(lines[0].contains("tz=Asia/Seoul") && lines[0].contains("tz_offset_min=540"))
        assertEquals(RideRecorder.HEADER, lines[1])
        val rows = lines.drop(2)
        assertTrue("rows=${rows.size}", rows.size in 45..55)
        val c = rows[0].split(',')
        assertEquals(15, c.size)
        // 열 0~11 은 디버그 재생 형식과 같다: t, lin, grav, gyro, lux, hour
        assertEquals("0", c[0]); assertEquals("1.000", c[1]); assertEquals("9.810", c[5]); assertEquals("0.300", c[9])
        assertEquals("1234.5", c[10]); assertEquals(9.0f, c[11].toFloat(), 0.001f); assertEquals("0", c[12]); assertEquals("0", c[13])
        assertFalse(r.active)
    }

    @Test fun unknownLightAndProximity_areMarked() {
        val row = RideRecorder.formatRow(5, Vec3(0f, 0f, 0f), Vec3(0f, 9.8f, 0f), FloatArray(3), Float.NaN, 13.5f, -1, 5, 42L)
        val c = row.split(',')
        assertEquals("NaN", c[10]); assertEquals("-1", c[12]); assertEquals("1", c[13]) // 회전은 0..3
        assertEquals("NaN".toFloat().isNaN(), true) // 앱 재생기(Kotlin toFloat)도 읽을 수 있는 표기
    }

    @Test fun keepsOnlyNewestFive_andDeleteSparesActiveFile() {
        val dir = Files.createTempDirectory("rides").toFile()
        for (d in 10..17) java.io.File(dir, "ride_202612${d}_080000.csv").writeText("x")
        java.io.File(dir, "notes.txt").writeText("not a ride")
        RideRecorder.prune(dir, RideRecorder.KEEP)
        val left = RideRecorder.list(dir).map { it.name }
        assertEquals(5, left.size)
        assertEquals("ride_20261217_080000.csv", left.first())
        assertTrue(java.io.File(dir, "notes.txt").exists())
        assertEquals(4, RideRecorder.deleteAll(dir, exceptName = "ride_20261217_080000.csv"))
        assertEquals(listOf("ride_20261217_080000.csv"), RideRecorder.list(dir).map { it.name })
    }

    @Test fun nameCheck_rejectsTraversal() {
        assertFalse(RideRecorder.NAME_RE.matches("../session_log.csv"))
        assertFalse(RideRecorder.NAME_RE.matches("ride_20261217_080000.csv/../../x"))
        assertFalse(RideRecorder.NAME_RE.matches("ride_x.csv"))
    }

    @Test fun stopsAfterThreeHours() {
        val dir = Files.createTempDirectory("rides").toFile()
        val r = RideRecorder(dir)
        r.start(0L, 0L, seoul)
        assertTrue(r.onAccel(RideRecorder.MAX_MS, 0L, Vec3(0f, 0f, 0f), Vec3(0f, 9.8f, 0f), 0))
        assertFalse(r.onAccel(RideRecorder.MAX_MS + 1, 0L, Vec3(0f, 0f, 0f), Vec3(0f, 9.8f, 0f), 0))
        assertFalse(r.active)
    }
}
