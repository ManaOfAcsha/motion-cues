package io.github.manaofacsha.ridedots.ai

import io.github.manaofacsha.ridedots.i18n.T
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class BanditTest {
    // 글 확인은 한국어 기준(기기 언어와 상관없이)
    init { T.override = "ko" }

    private val w: (Signal) -> Double = { 0.3 }

    @Test fun beta_sampler_has_right_mean() {
        val rnd = Random(1)
        for ((a, b) in listOf(1.0 to 1.0, 2.0 to 8.0, 0.5 to 0.5, 30.0 to 10.0)) {
            val m = (0 until 20000).map { Bandit.beta(rnd, a, b) }.average()
            assertEquals("Beta($a,$b)", a / (a + b), m, 0.01)
        }
    }

    /**
     * 사람: 깊이 점이면 30%, 균일 50%, 수평선 55%, 이른 알림 45% 확률로 불편.
     * 독립 모의 10번(각 150탑승): 톰슨 샘플링이 대부분 깊이 점을 가장 자주 쓰고, 무작위로 고르는 것보다 불편한 탑승이 적다.
     */
    @Test fun thompson_sampling_converges_to_best_arm() {
        val sick = mapOf(Remedy.UNIFORM to 0.5, Remedy.DEPTH to 0.3, Remedy.HORIZON to 0.55, Remedy.EARLY to 0.45,
            Remedy.GAIN_LOW to 0.5, Remedy.GAIN_HIGH to 0.5) // v0.15.0 움직임 폭 팔 추가
        var bestMost = 0; var badTs = 0; var badRandom = 0
        for (run in 0 until 10) {
            val rnd = Random(100 + run)
            val rides = mutableListOf<RideRecord>()
            repeat(250) { i -> // v0.15.0 팔 6개(움직임 폭 추가)라 150→250 탑승
                val s = Bandit.state(rides, Remedy.entries, w, seed = i.toLong())
                val arm = Bandit.choose(s, rnd)
                val bad = rnd.nextDouble() < sick[arm]!!
                if (bad) badTs++
                if (rnd.nextDouble() < sick.values.average()) badRandom++
                rides += RideRecord("b$i", i.toLong(), 9, 30, quick = if (bad) 2 else 0, remedy = arm.id, chosenByBandit = true,
                    minutes = listOf(Forecast.Minute(30, 6.0, 1.0, 0.1, 0.5)))
            }
            val counts = rides.groupingBy { it.remedy }.eachCount()
            if (counts.maxByOrNull { it.value }!!.key == Remedy.DEPTH.id) bestMost++
            if (run == 0) println("[밴딧] 150번 중 고른 횟수 $counts · 최선일 확률 ${Bandit.state(rides, Remedy.entries, w).pBest}")
        }
        println("[밴딧] 모의 10번: 깊이 점을 가장 많이 쓴 경우 $bestMost/10 · 불편한 탑승 톰슨 $badTs vs 무작위 $badRandom (2500탑승)")
        assertTrue(bestMost >= 8)
        assertTrue(badTs < badRandom)
    }

    @Test fun learning_until_enough_and_easy_rides_count_less() {
        val easy = RideRecord("e", 0, 9, 30, quick = 0, remedy = "depth", minutes = listOf(Forecast.Minute(30, 1.0, 0.1, 0.1, 0.5)))
        val hard = RideRecord("h", 1, 9, 30, quick = 0, remedy = "depth", minutes = listOf(Forecast.Minute(30, 10.0, 1.0, 0.1, 0.5)))
        // 무게 = 분당 노출 에너지 ÷ 중앙값(0.2..1). 쉬운 길에서 편했던 건 약하게.
        val typical = 25.0 / 30
        val (_, we) = Bandit.outcome(easy, w, typical)!!
        val (_, wh) = Bandit.outcome(hard, w, typical)!!
        assertEquals(0.2, we, 1e-9); assertEquals(1.0, wh, 1e-9)
        // 일찍 불편해져 그만둔 탑승(노출량 작음)도 확실한 불편이면 무게를 줄이지 않는다
        val earlySick = RideRecord("q", 3, 9, 8, onsetMin = 7.5, remedy = "depth", minutes = listOf(Forecast.Minute(8, 1.0, 0.8, 0.1, 0.5)))
        assertEquals(1.0 to 1.0, Bandit.outcome(earlySick, w, typical))
        // 점이 없던 탑승('none')은 어느 팔에도 안 센다, 스스로 고른 탑승은 약하게
        val none = RideRecord("n", 4, 9, 30, quick = 2, remedy = Remedy.NONE_ID, minutes = listOf(Forecast.Minute(30, 6.0, 1.0, 0.1, 0.5)))
        val self = RideRecord("u", 5, 9, 30, quick = 2, remedy = "uniform", chosenByBandit = false, minutes = listOf(Forecast.Minute(30, 6.0, 1.0, 0.1, 0.5)))
        val st2 = Bandit.state(listOf(none, self), Remedy.entries, w)
        assertEquals(1, st2.arms.first { it.remedy == Remedy.UNIFORM }.rides)
        assertEquals(Bandit.SELF_CHOSEN_WEIGHT, st2.arms.first { it.remedy == Remedy.UNIFORM }.weight, 1e-9)
        val s = Bandit.state(listOf(easy, hard), Remedy.entries, w)
        assertTrue(s.learning)
        assertTrue(Bandit.headline(s, null).contains("배우는 중"))
        assertTrue(Bandit.headline(s, "쉬어요").contains("쉬어요"))
        // 짧고 단서 없는 탑승은 셈에서 뺀다
        assertEquals(null, Bandit.outcome(RideRecord("s", 2, 9, 3, minutes = listOf(Forecast.Minute(3, 1.0, 0.5, 0.1, 0.5))), w, typical))
    }
}
