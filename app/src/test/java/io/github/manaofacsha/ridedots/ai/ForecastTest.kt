package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

class ForecastTest {
    // 글 확인은 한국어 기준(기기 언어와 상관없이)
    init { T.override = "ko" }

    private val noWeak: (Signal) -> Double = { 0.0 }

    /** 합성 탑승: 분당 에너지 증가율 rate(대략 일정 + 잡음), 개인 문턱 노출량 threshold 에 닿으면(잡음 포함) '속 불편해요'. */
    private fun ride(rnd: Random, id: Int, threshold: Double, minutes: Int = 40, screen: Double = 0.8, press: Boolean = true): RideRecord {
        val rate = 2.1 * exp(rnd.nextDouble(-0.6, 0.6))
        val thr = threshold * exp(rnd.nextDouble(-0.15, 0.15))
        var e = 0.0
        val mins = mutableListOf<Forecast.Minute>()
        val energy = mutableListOf<Double>()
        var onset: Double? = null
        for (m in 1..minutes) {
            e += rate * exp(rnd.nextDouble(-0.3, 0.3))
            energy += e
            val d = sqrt(e)
            val e5 = energy.getOrNull(energy.size - 6) ?: 0.0
            mins += Forecast.Minute(m, d, sqrt(e - e5), 0.2, screen)
            if (d >= thr) { onset = m + 0.5; break }
        }
        return RideRecord("r$id", id * 1000L, 14, mins.last().minute, onsetMin = if (press) onset else null, minutes = mins)
    }

    @Test fun prior_is_sane_and_rises_with_dose() {
        val t = Forecast.train(emptyList(), noWeak)
        val calm = t.model.predict(Forecast.features(Forecast.Minute(2, 0.5, 0.3, 0.1, 0.5), 14))
        val rough = t.model.predict(Forecast.features(Forecast.Minute(20, 8.0, 3.0, 0.2, 1.0), 14))
        assertTrue("calm=$calm", calm < 0.1)
        assertTrue("rough=$rough", rough in 0.3..0.7)
        assertTrue(!t.learned)
    }

    @Test fun examples_label_minutes_before_onset_and_censor_end() {
        val mins = (1..20).map { Forecast.Minute(it, it * 0.3, 1.0, 0.1, 0.5) }
        val withOnset = Forecast.examples(RideRecord("a", 0, 12, 20, onsetMin = 12.5, minutes = mins), noWeak)
        assertEquals(12, withOnset.size) // 1..12 분(12.5 전)
        assertEquals(10, withOnset.count { it.y == 1.0 }) // 3..12 분이 10분 안
        val noOnset = Forecast.examples(RideRecord("b", 0, 12, 20, minutes = mins), noWeak)
        assertEquals(19, noOnset.size) // 끝나기 10분 안쪽은 본 만큼만 무게(중도절단)
        assertTrue(noOnset.all { it.y == 0.0 })
        assertEquals(Forecast.MINUTE_WEIGHT * 0.5, noOnset.single { it.x[4] == 15 / 30.0 }.w, 1e-9)
        val good = Forecast.examples(RideRecord("c", 0, 12, 20, quick = 0, minutes = mins), noWeak)
        assertEquals(20, good.size)
        val weak = Forecast.examples(RideRecord("d", 0, 12, 20, signals = listOf(SignalEvent(Signal.BREATH, 15)), minutes = mins)) { 0.3 }
        // '화면 끄고 안 봄'은 예보 학습에서 뺀다(특징 screen 과 겹침) → 불편 없음처럼 중도절단 규칙
        assertEquals(19, Forecast.examples(RideRecord("d2", 0, 12, 20, signals = listOf(SignalEvent(Signal.SCREEN_AWAY, 15)), minutes = mins)) { 0.3 }.size)
        // 미리 알림 뒤 15분 안의 신호는 알림 때문일 수 있어 안 씀 + 불편 없이 끝났으면 '괜찮았음'은 알림 때까지만
        val warned = Forecast.examples(RideRecord("w", 0, 12, 20, signals = listOf(SignalEvent(Signal.BREATH, 15)), minutes = mins, warnedMin = 12.0)) { 0.3 }
        assertTrue(warned.all { it.y == 0.0 })
        assertEquals(11, warned.size) // 1..11 분(12분에 알림 → 본 만큼)
        assertEquals(14, weak.size)
        assertEquals(10, weak.count { it.y == 0.3 })
    }

    /** 수렴: 문턱이 일반 기준(8)의 절반인 '멀미 잘하는 사람'의 기록으로 배우면, 문턱 근처의 예보가 사전값보다 크게 오르고 새 탑승 예측 손실이 준다. */
    @Test fun learns_a_sensitive_person_and_beats_prior_on_new_rides() {
        val rnd = Random(11)
        val train = (0 until 25).map { ride(rnd, it, threshold = 4.0) }
        val test = (100 until 140).map { ride(rnd, it, threshold = 4.0) }
        val prior = Forecast.train(emptyList(), noWeak).model
        val t = Forecast.train(train, noWeak)
        assertTrue(t.learned)
        val near = Forecast.features(Forecast.Minute(6, 3.6, 2.4, 0.2, 0.8), 14)
        assertTrue("prior=${prior.predict(near)} learned=${t.model.predict(near)}", t.model.predict(near) > prior.predict(near) + 0.15)
        fun loss(m: Forecast.Model) = test.flatMap { Forecast.examples(it, noWeak) }.map { Forecast.logLoss(m.predict(it.x), it.y) }.average()
        val lp = loss(prior); val lt = loss(t.model)
        println("[수렴] 새 탑승 40번 로그 손실: 사전값 %.3f → 학습 %.3f".format(lp, lt))
        assertTrue("prior=$lp learned=$lt", lt < lp * 0.8)
    }

    /** 보정: 알려진 확률 모형에서 뽑은 라벨로 배우면, 앞선 기록만 보고 낸 예보(검증)의 구간별 평균이 실제 비율과 맞는다. */
    private fun simRides(rnd: Random, n: Int, truth: DoubleArray, off: Int = 0) = (0 until n).map { id0 -> val id = id0 + off

            val rate = 2.1 * exp(rnd.nextDouble(-0.7, 0.7))
            var e = 0.0; val energy = mutableListOf<Double>(); val mins = mutableListOf<Forecast.Minute>()
            var onset: Double? = null
            for (m in 1..45) {
                e += rate; energy += e
                val mm = Forecast.Minute(m, sqrt(e), sqrt(e - (energy.getOrNull(energy.size - 6) ?: 0.0)), 0.2, rnd.nextDouble())
                mins += mm
                // 1분마다 위험률: 10분 안 확률이 p 가 되도록 분당 h = 1-(1-p)^(1/10)
                val p = 1 / (1 + exp(-Forecast.features(mm, 14).indices.sumOf { truth[it] * Forecast.features(mm, 14)[it] }))
                val h = 1 - Math.pow(1 - p, 0.1)
                if (rnd.nextDouble() < h) { onset = m + 0.5; break }
            }
            RideRecord("c$id", id.toLong(), 14, mins.last().minute, onset, minutes = mins)
        }

    @Test fun prequential_calibration_is_close() {
        val rnd = Random(5)
        val truth = doubleArrayOf(-3.0, 2.5, 0.6, 0.0, 0.3, 0.5, 0.0, 0.0)
        val rides = simRides(rnd, 80, truth)
        val t = Forecast.train(rides, noWeak)
        val fresh = simRides(rnd, 200, truth, 1000).flatMap { Forecast.examples(it, noWeak) }
        for (b in 0 until 5) {
            val sel = fresh.filter { val p = t.model.predict(it.x); p >= b * 0.2 && p < (b + 1) * 0.2 }
            val wp = sel.sumOf { it.w * t.model.predict(it.x) } / sel.sumOf { it.w }; val wy = sel.sumOf { it.w * it.y } / sel.sumOf { it.w }
            println("   [최종 모델·새 탑승] 구간 예보 %.2f → 실제 %.2f (n=%d)".format(wp, wy, sel.size))
        }
        val c = t.calibration
        println("[보정] 예보 ${c.n}개: 평균 예보 %.3f · 실제 %.3f · 브라이어 %.3f (기준 %.3f, 나아짐 %.0f%%)".format(c.meanP, c.meanY, c.brier, c.brierBase, c.skill * 100))
        c.bins.forEach { (p, y, n) -> println("   구간 예보 %.2f → 실제 %.2f (n=%d)".format(p, y, n)) }
        assertEquals(c.meanY, c.meanP, 0.06)
        for ((p, y, n) in c.bins) if (n >= 150) assertEquals("bin p=$p", p, y, 0.15)
        assertTrue("skill=${c.skill}", c.skill > 0.05)
    }

    @Test fun weak_labels_move_the_model_less_than_strong_ones() {
        val rnd = Random(3)
        val strong = (0 until 15).map { ride(rnd, it, 4.0) }
        val weakOnly = strong.map { r -> r.copy(onsetMin = null, signals = r.onsetMin?.let { listOf(SignalEvent(Signal.BREATH, it.toInt())) } ?: emptyList()) }
        val near = Forecast.features(Forecast.Minute(6, 3.6, 2.4, 0.2, 0.8), 14)
        val prior = Forecast.train(emptyList(), noWeak).model.predict(near)
        val s = Forecast.train(strong, noWeak).model.predict(near)
        val w = Forecast.train(weakOnly) { 0.2 }.model.predict(near)
        assertTrue("prior=$prior weak=$w strong=$s", w < s && kotlin.math.abs(w - prior) < kotlin.math.abs(s - prior))
    }

    @Test fun now_gives_eta_and_reason() {
        val rnd = Random(2)
        val t = Forecast.train((0 until 10).map { ride(rnd, it, 6.0) }, noWeak)
        val early = Forecast.now(t, Forecast.Minute(2, 1.0, 1.0, 0.2, 0.9), 14)
        assertEquals(Forecast.Level.CLEAR, early.level)
        assertNotNull(early.minutesToSoon)
        val later = Forecast.now(t, Forecast.Minute(8, 3.5, 2.6, 0.2, 0.9), 14)
        assertTrue("${early.minutesToSoon} > ${later.minutesToSoon}", later.minutesToSoon!! < early.minutesToSoon!!)
        // 흔들림이 거의 없으면 1시간 안에 '곧 불편'이 안 온다
        val calm = Forecast.now(t, Forecast.Minute(3, 0.3, 0.05, 0.2, 0.0), 14)
        assertNull(calm.minutesToSoon)
        // 최근 5분 노출이 평소보다 훨씬 크면 이유 = 빨리 쌓임
        val fast = Forecast.now(t, Forecast.Minute(6, 4.0, 6.0, 0.2, 0.5), 14)
        assertEquals("흔들림이 평소보다 빨리 쌓여서", fast.reason)
    }

    @Test fun reliability_learns_from_confirmed_rides() {
        val base = SignalReliability.estimate(emptyList())[Signal.SCREEN_AWAY]!!.mean
        val hits = (0 until 6).map { RideRecord("h$it", it.toLong(), 9, 30, onsetMin = 12.0, signals = listOf(SignalEvent(Signal.SCREEN_AWAY, 13))) }
        // 미리 알림 바로 뒤의 신호는 신뢰도 셈에도 안 들어간다
        val afterWarn = hits.map { it.copy(warnedMin = 10.0) }
        assertEquals(base, SignalReliability.estimate(afterWarn)[Signal.SCREEN_AWAY]!!.mean, 1e-9)
        val up = SignalReliability.estimate(hits)[Signal.SCREEN_AWAY]!!.mean
        val misses = (0 until 6).map { RideRecord("m$it", it.toLong(), 9, 30, quick = 0, signals = listOf(SignalEvent(Signal.SCREEN_AWAY, 13))) }
        val down = SignalReliability.estimate(misses)[Signal.SCREEN_AWAY]!!.mean
        // 확실한 라벨이 없는 탑승은 셈에 안 들어감
        val unlabeled = (0 until 6).map { RideRecord("u$it", it.toLong(), 9, 30, signals = listOf(SignalEvent(Signal.SCREEN_AWAY, 13))) }
        assertEquals(base, SignalReliability.estimate(unlabeled)[Signal.SCREEN_AWAY]!!.mean, 1e-9)
        assertTrue("$down < $base < $up", down < base && up > base)
        assertTrue(up <= SignalReliability.CAP)
        assertEquals(0.0, ln(1.0), 0.0)
    }

    @Test fun store_roundtrip() {
        val f = java.io.File.createTempFile("aistore", ".csv"); f.delete()
        val st = AiStore(f)
        val r = RideRecord("x1", 123L, 8, 25, 12.5, null, listOf(SignalEvent(Signal.BREATH, 10), SignalEvent(Signal.STOP_EARLY, 25)), Remedy.DEPTH.id, true,
            listOf(Forecast.Minute(1, 0.5, 0.5, 0.1, 1.0), Forecast.Minute(2, 0.9, 0.8, 0.2, 0.5, true)), warnedMin = 9.5)
        st.upsert(r.copy(id = "none1", startMs = 124L, remedy = Remedy.NONE_ID))
        assertEquals(Remedy.NONE_ID, st.readAll().first { it.id == "none1" }.remedy)
        st.upsert(r)
        assertTrue(st.setQuick("x1", 2))
        val back = st.readAll().first { it.id == "x1" }
        assertEquals(r.copy(quick = 2), back)
        st.clear(); assertTrue(st.readAll().isEmpty())
    }

    /** 최악 크기(탑승 80번 × 90분) 학습 시간 — 폰은 이보다 몇 배 느릴 수 있어 백그라운드에서 부른다. */
    @Test fun worst_case_training_time() {
        val rnd = Random(9)
        val rides = (0 until 80).map { ride(rnd, it, 1e9, minutes = 90) }
        Forecast.train(rides.take(5), noWeak) // 데우기
        val t0 = System.nanoTime()
        val t = Forecast.train(rides, noWeak)
        val ms = (System.nanoTime() - t0) / 1e6
        println("[시간] 탑승 80번 × 90분(1분 기록 7,200개) 학습 %.0f ms (PC JVM)".format(ms))
        assertTrue(t.ridesUsed == 80)
    }
}
