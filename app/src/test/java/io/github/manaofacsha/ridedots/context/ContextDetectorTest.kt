package io.github.manaofacsha.ridedots.context

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 합성 신호로 규칙이 의도대로 갈리는지 본다. 실제 기기 신호로 맞춘 값이 아니다(기준값은 [추정]).
 * 50 Hz 가속 + 5 Hz 자기장.
 */
class ContextDetectorTest {
    private val rnd = Random(3)
    private var t = 0L

    private data class Sig(
        val vert: (Double) -> Double,
        val horiz: (Double) -> Double = { 0.0 },
        val tiltDeg: (Double) -> Double = { 0.0 },
        val mag: (Double) -> Double = { 45.0 },
        val hand: (Double) -> Boolean = { false },
    )

    private fun run(d: ContextDetector, s: Sig, sec: Double): List<Ctx> {
        val out = mutableListOf<Ctx>()
        val n = (sec * 50).toInt()
        for (i in 0 until n) {
            val ts = t / 1e9
            val a = Math.toRadians(s.tiltDeg(ts))
            d.onAccel(s.vert(ts).toFloat(), s.horiz(ts).toFloat(), sin(a).toFloat(), 0f, cos(a).toFloat(), s.hand(ts), t)?.let { out += it }
            if (i % 10 == 0) d.onMag(s.mag(ts).toFloat())
            t += 20_000_000L
        }
        return out
    }

    private fun noise(sd: Double) = { _: Double -> rnd.nextGaussian() * sd }

    private val walking = Sig(vert = { ts -> 2.5 * sin(2 * PI * 1.9 * ts) + rnd.nextGaussian() * 0.3 }, horiz = { 0.4 })
    private val car = Sig(vert = noise(0.18), horiz = { ts -> 0.6 + 0.4 * sin(2 * PI * 0.15 * ts) }, mag = { 45.0 + rnd.nextGaussian() * 0.5 })
    private val smoothCar = Sig(vert = noise(0.04), horiz = { ts -> 0.5 + 0.3 * sin(2 * PI * 0.1 * ts) })
    private val subway = Sig(vert = noise(0.15), horiz = { 0.3 }, mag = { ts -> 45.0 + 8 * sin(2 * PI * 0.5 * ts) + rnd.nextGaussian() * 2 })
    private val desk = Sig(vert = noise(0.01), horiz = { 0.01 })
    private val sofaHand = Sig(vert = noise(0.035), horiz = { 0.03 }, tiltDeg = { ts -> 0.5 * sin(ts) })
    private val boat = Sig(vert = noise(0.03), horiz = { 0.05 }, tiltDeg = { ts -> 4.0 * sin(2 * PI * ts / 8.0) })
    private val fidget = Sig(vert = noise(0.5), horiz = { 0.5 }, hand = { true })

    @Test fun windowsClassify() {
        fun lastOf(s: Sig) = run(ContextDetector(), s, 30.0).last()
        assertEquals(Ctx.WALKING, lastOf(walking))
        assertEquals(Ctx.ROAD, lastOf(car))
        assertEquals(Ctx.ROAD, lastOf(smoothCar))
        assertEquals(Ctx.RAIL, lastOf(subway))
        assertEquals(Ctx.STILL, lastOf(desk))
        assertEquals(Ctx.BOAT, lastOf(boat))
        // 집에서 손에 들고 가만히: 탈것으로 보면 안 된다
        assertTrue(lastOf(sofaHand) in setOf(Ctx.STILL, Ctx.UNKNOWN))
        // 손으로 계속 만지작거리면 판단 보류
        assertEquals(Ctx.UNKNOWN, lastOf(fidget))
    }

    @Test fun stableNeedsMajorityAndSurvivesTrafficLights() {
        val d = ContextDetector()
        run(d, car, 20.0)
        assertEquals("창 2개로는 아직 확정 안 함", Ctx.UNKNOWN, d.stable)
        run(d, car, 20.0)
        assertEquals(Ctx.ROAD, d.stable)
        run(d, desk, 40.0) // 신호 대기 40초
        assertEquals(Ctx.ROAD, d.stable)
        run(d, car, 30.0)
        assertEquals(Ctx.ROAD, d.stable)
        assertTrue("veh=${d.vehicleSec}", d.vehicleSec >= 80.0) // 확정(3번째 창) 뒤부터 센다
    }

    @Test fun gettingOffIsDetected() {
        val d = ContextDetector()
        run(d, car, 120.0)
        assertEquals(Ctx.ROAD, d.stable)
        run(d, walking, 40.0) // 걷기 창 3개(약 30~40초)면 내린 것으로 본다
        assertEquals(Ctx.WALKING, d.stable)
        run(d, walking, 150.0)
        assertTrue("off=${d.offVehicleSec}", d.offVehicleSec >= 150.0)
        // 다시 타면 0 으로
        run(d, car, 60.0)
        assertEquals(Ctx.ROAD, d.stable)
        assertEquals(0.0, d.offVehicleSec, 0.0)
    }

    @Test fun parkedPhoneBecomesStill() {
        val d = ContextDetector()
        run(d, car, 60.0)
        run(d, desk, 70.0)
        assertEquals(Ctx.STILL, d.stable)
    }

    @Test fun deskFromStartIsStillNotVehicle() {
        val d = ContextDetector()
        run(d, desk, 70.0)
        assertEquals(Ctx.STILL, d.stable)
        assertEquals(0.0, d.vehicleSec, 0.0)
    }

    @Test fun trainToSubwaySwitch() {
        val d = ContextDetector()
        run(d, car, 60.0)
        run(d, subway, 60.0)
        assertEquals(Ctx.RAIL, d.stable)
    }
}
