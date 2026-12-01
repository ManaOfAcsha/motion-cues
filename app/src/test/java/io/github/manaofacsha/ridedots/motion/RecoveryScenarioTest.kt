package io.github.manaofacsha.ridedots.motion

import io.github.manaofacsha.ridedots.motion.RecoveryPlanner.Act
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

/**
 * v0.6.2 '화면 껐다 한참 뒤 켜면 점·선이 멈춰 있고 앱을 열면 다시 움직인다'(회장 제보 2026-12-01).
 * 실제 폰 대신 '가짜 폰'(센서가 오는지, 창이 실제로 그려지는지를 고장 모드로 정함)에 CueService 와 같은 배선으로
 * SensorWatchdog + RecoveryPlanner 를 붙여, 화면 꺼짐 20분 → 켜짐 뒤 회복 동작이 올바른지 본다.
 */
class RecoveryScenarioTest {

    /** 가짜 폰 + CueService 의 판단 배선(onTick·onWake·onScreenOff·onSensorChanged·onDraw)을 그대로 옮긴 것. */
    private class Phone(
        /** 긴 화면 꺼짐 뒤 센서가 안 오는 고장: 몇 번째 재등록부터 다시 오는지(0 = 바로, Int.MAX = 끝까지 안 옴). ALT 만 통하면 altOnly. */
        val sensorFixAfterRegs: Int = 0,
        val altOnly: Boolean = false,
        /** 긴 화면 꺼짐 뒤 옛 창이 안 그려지는 고장: 몇 번째로 새로 만든 창부터 그려지는지. */
        val drawFixAfterWindows: Int = 0,
    ) {
        val wd = SensorWatchdog()
        val pl = RecoveryPlanner()
        var now = 1_000_000L
        var screenOn = true          // 실제 화면
        var locked = false
        var svcScreenOn = true       // 서비스가 아는 화면 상태
        var sensorsRegistered = true
        var broken = false           // 긴 꺼짐 뒤 고장 모드
        var regsSinceBreak = 0
        var lastRegAlt = false
        var windowGen = 0
        var windowGenAtBreak = 0
        var pendingSince = Long.MIN_VALUE
        var lastFrame = Long.MIN_VALUE
        var fade = 1f
        var draws = 0
        val log = mutableListOf<String>()
        var notifiedStuck = 0
        var reportFailed = 0
        var recovered = 0

        fun sensorsFlow(): Boolean = screenOn && sensorsRegistered &&
            (!broken || (regsSinceBreak >= sensorFixAfterRegs && (!altOnly || lastRegAlt)))
        fun drawsWork(): Boolean = !broken || windowGen - windowGenAtBreak >= drawFixAfterWindows

        fun register(alt: Boolean) { sensorsRegistered = true; lastRegAlt = alt; if (broken) regsSinceBreak++ }
        fun recreate() { windowGen++; pendingSince = Long.MIN_VALUE; log += "recreate@$now" }

        fun wake(src: String) {
            svcScreenOn = true
            val acts = pl.onWake(now)
            log += "wake($src)=${acts.sorted()}"
            if (acts.isEmpty()) return
            lastFrame = Long.MIN_VALUE
            sensorsRegistered = false; register(false)
            wd.arm(now)
            if (Act.RECREATE_WINDOWS in acts) recreate()
        }
        fun screenOff() { if (!svcScreenOn) return; svcScreenOn = false; pl.onScreenOff(); sensorsRegistered = false }

        /** 1 ms 단위가 아니라 20 ms(50 Hz) 단위로 진행. 매 1000 ms 에 tick. */
        fun run(ms: Long, tick: Boolean = true) {
            val end = now + ms
            while (now < end) {
                now += 20
                if (sensorsFlow() && svcScreenOn) {
                    lastFrame = now
                    if (wd.onEvent(now) == SensorWatchdog.Action.RECOVERED) recovered++
                    // 점이 움직임(차 진동) → 그리기 요청
                    if (fade > 0f && pendingSince == Long.MIN_VALUE) pendingSince = now
                }
                if (pendingSince != Long.MIN_VALUE && screenOn && !locked && drawsWork()) {
                    pendingSince = Long.MIN_VALUE; draws++
                    if (pl.onDraw()) log += "drawRecovered@$now"
                }
                if (tick && now % 1000 == 0L) onTick()
            }
        }

        fun onTick() {
            val want = screenOn
            if (want != svcScreenOn) { if (want) wake("1초 점검") else screenOff() }
            val watching = svcScreenOn && screenOn
            when (wd.check(now, watching)) {
                SensorWatchdog.Action.REREGISTER -> { fade = 0f; log += "RR@$now"; sensorsRegistered = false; register(false); wd.arm(now) }
                SensorWatchdog.Action.REREGISTER_ALT -> { fade = 0f; log += "ALT@$now"; sensorsRegistered = false; register(true); wd.arm(now) }
                SensorWatchdog.Action.REPORT_FAILED -> { fade = 0f; reportFailed++; log += "FAILED@$now"; sensorsRegistered = false; register(false); wd.arm(now) }
                else -> {}
            }
            if (lastFrame != Long.MIN_VALUE && now - lastFrame < 100) fade = 1f
            if (watching && !locked && fade > 0f && pendingSince == Long.MIN_VALUE) pendingSince = now   // heartbeat
            val sensorAge = if (lastFrame == Long.MIN_VALUE) -1 else now - lastFrame
            val pendAge = if (pendingSince == Long.MIN_VALUE) -1 else now - pendingSince
            when (pl.checkDraw(now, watching && !locked, fade > 0f, sensorAge, pendAge)) {
                Act.RECREATE_WINDOWS -> recreate()
                Act.NOTIFY_STUCK -> { notifiedStuck++; log += "NOTIFY@$now" }
                else -> {}
            }
        }

        /** 화면 끄기 → offMin 분 → 켜기. signals: 서비스가 받는 켜짐 신호 순서(지연 ms, 이름). 빈 목록 = 신호 전부 놓침. */
        fun offOn(offMin: Int, breakIt: Boolean, signals: List<Pair<Long, String>>) {
            screenOn = false; screenOff()
            // 긴 꺼짐: CPU 가 자는 동안 1초 타이머도 안 돈다(tick=false).
            run(offMin * 60_000L, tick = false)
            if (breakIt) { broken = true; regsSinceBreak = 0; windowGenAtBreak = windowGen }
            screenOn = true
            var t = 0L
            for ((at, name) in signals) { run(at - t, tick = false); t = at; wake(name) }
        }

        fun dotsMoving(): Boolean = sensorsFlow() && drawsWork() && fade > 0f
    }

    private val allSignals = listOf(0L to "디스플레이 켜짐", 300L to "SCREEN_ON", 4_000L to "USER_PRESENT")

    @Test fun healthyPhone_twentyMinutesOff_noFalseAlarms() {
        val p = Phone()
        p.run(60_000)
        p.offOn(20, breakIt = false, signals = allSignals)
        p.run(120_000)
        assertTrue(p.dotsMoving())
        assertEquals("정상 폰: 센서 멈춤 0", 0, p.wd.stalls)
        assertEquals("정상 폰: 그리기 멈춤 0", 0, p.pl.drawStalls)
        assertEquals(0, p.notifiedStuck); assertEquals(0, p.reportFailed)
        // 디스플레이 켜짐 → 전체 회복 1번, 0.3초 뒤 SCREEN_ON 은 중복이라 생략, 4초 뒤 잠금 해제는 한 번 더(창 새로)
        assertEquals("wake(디스플레이 켜짐)=[REREGISTER_SENSORS, RECREATE_WINDOWS, RESET_FILTERS]", p.log.first { it.startsWith("wake") })
        assertTrue(p.log.contains("wake(SCREEN_ON)=[]"))
        assertEquals(2, p.pl.wakes)
    }

    @Test fun oldWindowStopsDrawing_recreatedOnWake() {
        // 원인 후보 B: 긴 꺼짐 뒤 옛 창이 안 그려짐 → 켜짐 때 창을 새로 만들면 바로 해결
        val p = Phone(drawFixAfterWindows = 1)
        p.run(10_000)
        p.offOn(20, breakIt = true, signals = allSignals)
        p.run(1_000)
        assertTrue("켜짐 1초 안에 점이 다시 움직여야 함 ${p.log}", p.dotsMoving())
        p.run(60_000)
        assertEquals(0, p.pl.drawStalls); assertEquals(0, p.notifiedStuck)
    }

    @Test fun allScreenSignalsMissed_tickStillRecovers() {
        // 원인 후보 C: 켜짐 방송·디스플레이 신호를 전부 놓침 → 1초 점검이 잡고 같은 회복을 한다
        val p = Phone(drawFixAfterWindows = 1)
        p.offOn(20, breakIt = true, signals = emptyList())
        p.run(2_000)
        assertTrue(p.log.any { it.startsWith("wake(1초 점검)") && "RECREATE_WINDOWS" in it })
        assertTrue("1초 점검으로도 회복 ${p.log}", p.dotsMoving())
    }

    @Test fun windowStaysStuck_drawWatchdogRecreatesThenNotifies() {
        // 창을 새로 만들어도 2번은 안 그려지는 고장: 그리기 감시가 2초+ 뒤 다시 만들어 회복
        val p = Phone(drawFixAfterWindows = 3)
        p.offOn(20, breakIt = true, signals = allSignals.take(2))
        p.run(15_000)
        assertTrue("그리기 감시가 창을 다시 만들어 회복 ${p.log}", p.dotsMoving())
        assertEquals(1, p.pl.drawStalls)
        assertEquals(0, p.notifiedStuck)
        // 끝까지 안 그려지는 고장: 3번 다시 만든 뒤 '누르면 다시 시작' 알림 1번, 이후 30초마다 조용히 재시도
        val q = Phone(drawFixAfterWindows = Int.MAX_VALUE)
        q.offOn(20, breakIt = true, signals = allSignals.take(1))
        q.run(20_000)
        assertEquals("알림은 한 번 ${q.log}", 1, q.notifiedStuck)
        val recreatesAt20s = q.log.count { it.startsWith("recreate") }
        assertEquals("켜짐 1 + 감시 3", 4, recreatesAt20s)
        q.run(65_000)
        assertEquals(1, q.notifiedStuck)
        assertTrue("천천히 재시도", q.log.count { it.startsWith("recreate") } in 5..7)
    }

    @Test fun sensorsSilentAfterWake_ladderRegisterThenAltThenReport() {
        // 원인 후보 A: 긴 꺼짐 뒤 같은 속도로는 센서가 안 옴, 다른 속도(ALT)로 붙이면 옴
        val p = Phone(sensorFixAfterRegs = 0, altOnly = true)
        p.offOn(20, breakIt = true, signals = allSignals.take(2))
        p.run(4_000)
        assertTrue("2.5초 넘게 안 오면 1단계 재등록 ${p.log}", p.log.any { it.startsWith("RR@") })
        assertEquals("멈춘 점은 숨김", 0f, p.fade, 0f)
        p.run(4_000)
        assertTrue("2단계 다른 속도 ${p.log}", p.log.any { it.startsWith("ALT@") })
        p.run(2_000)
        assertEquals(1, p.recovered)
        assertTrue(p.dotsMoving())
        assertEquals(0, p.reportFailed)

        // 끝까지 안 오는 경우: 3단계 알림, 이후 10초마다 1·2단계 번갈아
        val q = Phone(sensorFixAfterRegs = Int.MAX_VALUE)
        q.offOn(20, breakIt = true, signals = allSignals.take(1))
        q.run(10_000)
        assertEquals(1, q.reportFailed)
        q.run(45_000)
        assertEquals("알림은 한 번", 1, q.reportFailed)
        val retries = q.log.filter { it.startsWith("RR@") || it.startsWith("ALT@") }
        assertTrue("느린 재시도에서 두 방식 모두 ${q.log}", retries.count { it.startsWith("ALT@") } >= 2 && retries.size >= 5)
        assertEquals("센서가 안 오는 동안 그리기 감시는 끼어들지 않음", 0, q.pl.drawStalls)
    }

    @Test fun lockScreenAndStillCarDoNotTriggerRecreate() {
        val p = Phone()
        p.offOn(20, breakIt = false, signals = allSignals.take(2))
        p.locked = true              // 잠금 화면 위에선 점 창이 안 그려지는 게 정상
        p.run(30_000)
        assertEquals(0, p.pl.drawStalls)
        p.locked = false
        p.wake("USER_PRESENT")
        p.run(10_000)
        assertEquals(0, p.pl.drawStalls)
        assertFalse(p.pl.stuckNotified)
    }

    @Test fun diagLogKeepsThirtyMinutes() {
        val log = DiagLog()
        for (i in 0..3600) log.add(i * 1000L, 1_700_000_000_000L + i * 1000L, "line $i")
        val e = log.entries(3_600_000L)
        assertEquals("최근 30분만", 1801, e.size)
        assertEquals("line 1800", e.first().text)
        val text = log.format(3_600_000L, TimeZone.getTimeZone("UTC"))
        assertTrue(text.lines().last().endsWith("line 3600"))
        val capped = DiagLog(maxEntries = 10)
        repeat(50) { capped.add(it.toLong(), 0, "x$it") }
        assertEquals(10, capped.entries(50).size)
    }
}
