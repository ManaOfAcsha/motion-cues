package io.github.manaofacsha.ridedots.research

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class SessionLogTest {
    private fun tmp(): File = File(Files.createTempDirectory("rd").toFile(), SessionLog.FILE_NAME)

    private fun session(id: String) = SessionLog.Session(
        id = id, startMs = 1_700_000_000_000, endMs = 1_700_000_600_000, condition = "cues_on",
        assignment = "random_block", scheduleIndex = 3, overlayOk = true, preset = "default",
        dotSizeDp = 8, dotCount = 8, opacityPct = 70, sensitivityPct = 100, autoHide = true, cutoffHz = 2f,
        settingsChanged = false, sensorSource = "linear+gravity", gyroGuard = true, samples = 30000,
        meanAcc = 0.5f, p95Acc = 1.2f, maxAcc = 2.5f, movingFraction = 0.4f, visibleFraction = 0.9f,
        screenOffSec = 12, endReason = "user", appVersion = "0.2.0",
    )

    @Test fun appendAndFillSurvey() {
        val log = SessionLog(tmp())
        log.append(session("aaaa1111"))
        log.append(session("bbbb2222"))
        assertEquals(2, log.count())
        assertTrue(log.fillSurvey("aaaa1111", "bus", "reading", 4, 1, 1_700_000_700_000))
        assertFalse(log.fillSurvey("nope", "bus", "reading", 4, 1, 0))
        val rows = log.readRows()
        assertEquals("4", rows[0]["misc_max"])
        assertEquals("bus", rows[0]["ride_type"])
        assertEquals("", rows[1]["misc_max"])
        assertEquals("random_block", rows[0]["assignment"])
        assertEquals(SessionLog.SCHEMA.toString(), rows[0]["schema"])
        assertEquals(SessionLog.HEADER, log.file.readLines().first())
    }

    @Test fun duplicateIdNotAppendedTwice() {
        val log = SessionLog(tmp())
        log.append(session("aaaa1111"))
        log.append(session("aaaa1111"))
        assertEquals(1, log.count())
    }

    @Test fun migratesV010FileByColumnName() {
        val f = tmp()
        // v0.1.0 형식(21열) 파일
        val oldHeader = "session_id,start_local,end_local,duration_s,condition,dot_size_dp,dot_count,opacity_pct," +
            "sensitivity_pct,auto_hide,sensor_source,samples,mean_horiz_acc_ms2,p95_horiz_acc_ms2,max_horiz_acc_ms2," +
            "moving_fraction,ride_type,screen_use,misc_max,misc_end,app_version"
        val oldRow = "old00001,2026-11-30T08:00:00+0900,2026-11-30T08:30:00+0900,1800,cues_off,8,8,60,100,1," +
            "linear+gravity,90000,0.400,1.100,2.000,0.300,car_back,video,5,2,0.1.0"
        f.writeText("$oldHeader\n$oldRow\n")
        val log = SessionLog(f)
        log.append(session("new00002"))
        val rows = log.readRows()
        assertEquals(SessionLog.HEADER, f.readLines().first())
        assertEquals(2, rows.size)
        val old = rows[0]
        assertEquals("cues_off", old["condition"])
        assertEquals("5", old["misc_max"])
        assertEquals("car_back", old["ride_type"])
        assertEquals("0.1.0", old["app_version"])
        assertEquals("", old["preset"])
        // 예전 줄에도 설문을 채울 수 있다
        assertTrue(log.fillSurvey("old00001", "bus", "reading", 7, 3, 0))
        assertEquals("7", log.readRows()[0]["misc_max"])
    }

    @Test fun lineRoundTripAndCommaSafety() {
        val row = session("cccc3333").toRow().toMutableMap()
        row["preset"] = "evil,preset\nx"
        val back = SessionLog.fromLine(SessionLog.toLine(row))
        assertEquals("evil preset x", back["preset"])
        assertEquals("cccc3333", back["session_id"])
        assertEquals("600", back["duration_s"])
    }

    @Test fun clearRemovesFiles() {
        val log = SessionLog(tmp())
        log.append(session("dddd4444"))
        log.clear()
        assertEquals(0, log.count())
        assertFalse(log.file.exists())
    }
}
