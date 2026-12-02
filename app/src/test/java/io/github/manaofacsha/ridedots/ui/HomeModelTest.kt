package io.github.manaofacsha.ridedots.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeModelTest {
    private val on = HomeInputs(hasOverlay = true, running = true)
    private val off = HomeInputs(hasOverlay = true, running = false)

    @Test fun status_priorities() {
        assertEquals(HomeStatus.NO_PERMISSION, HomeModel.status(off.copy(hasOverlay = false)))
        assertEquals(HomeStatus.OFF, HomeModel.status(off))
        assertEquals(HomeStatus.MOVING, HomeModel.status(on))
        assertEquals(HomeStatus.RESTING, HomeModel.status(on.copy(resting = true)))
        assertEquals(HomeStatus.AUTO_HIDDEN, HomeModel.status(on.copy(active = false, resting = true)))
        assertEquals(HomeStatus.SENSOR_PROBLEM, HomeModel.status(on.copy(sensorStalled = true, active = false)))
        // 화면이 꺼져 센서를 멈춘 건 문제가 아님
        assertEquals(HomeStatus.MOVING, HomeModel.status(on.copy(sensorStalled = true, screenOn = false)))
        // 비교용 숨김 탑승은 센서 문제보다 먼저(점이 안 보이는 게 정상)
        assertEquals(HomeStatus.HIDDEN_COMPARISON, HomeModel.status(on.copy(research = true, showCues = false, sensorStalled = true)))
    }

    @Test fun notice_one_at_a_time_in_order() {
        val all = off.copy(hasOverlay = false, lastProblem = "x", notifBlocked = true, pendingSurveys = 2, updateReadyName = "0.3.0")
        // 권한 없음은 상태 카드 + 주 버튼('권한 켜고 시작')이 맡는다 → 카드 없음
        assertNull(HomeModel.notice(all))
        assertEquals(NoticeKind.PROBLEM, HomeModel.notice(all.copy(hasOverlay = true)))
        assertEquals(NoticeKind.NOTIF_OFF, HomeModel.notice(all.copy(hasOverlay = true, lastProblem = null)))
        assertEquals(NoticeKind.SURVEY, HomeModel.notice(all.copy(hasOverlay = true, lastProblem = null, notifBlocked = false)))
        assertEquals(null, HomeModel.notice(off.copy(updateReadyName = "0.3.0")))
        assertEquals(UpdateBanner("새 버전 0.3.0 · 설치", true), HomeModel.banner(off.copy(updateReadyName = "0.3.0")))
        assertNull(HomeModel.notice(off))
    }

    @Test fun battery_warning_after_notif_before_survey_and_update() {
        val b = off.copy(batteryRestricted = true, pendingSurveys = 1, updateReadyName = "0.3.1")
        assertEquals(NoticeKind.BATTERY_OFF, HomeModel.notice(b))
        assertEquals(NoticeKind.NOTIF_OFF, HomeModel.notice(b.copy(notifBlocked = true)))
        assertEquals(NoticeKind.PROBLEM, HomeModel.notice(b.copy(lastProblem = "x")))
        // 켜진 동안에도 보인다(점이 굳는 원인이 될 수 있으므로)
        assertEquals(NoticeKind.BATTERY_OFF, HomeModel.notice(on.copy(batteryRestricted = true)))
        // 권한 없음 화면에서는 권한이 먼저
        assertNull(HomeModel.notice(b.copy(hasOverlay = false)))
        // 허용되면 사라지고 다음 순서(설문)
        assertEquals(NoticeKind.SURVEY, HomeModel.notice(b.copy(batteryRestricted = false)))
    }

    @Test fun update_is_not_installable_while_riding() {
        assertEquals(false, HomeModel.banner(on.copy(updateReadyName = "0.3.0"))!!.installNow)
        // 탑승 중에는 설문 카드도 띄우지 않음(내린 뒤)
        assertEquals(null, HomeModel.notice(on.copy(updateReadyName = "0.3.0", pendingSurveys = 1)))
        // 꺼져 있을 때 남은 '문제'는 켜진 동안엔 카드로 보이지 않음
        assertNull(HomeModel.notice(on.copy(lastProblem = "옛 문제")))
        // 켜진 동안 센서 문제는 상태 카드가 말한다
        assertNull(HomeModel.notice(on.copy(sensorStalled = true)))
    }

    @Test fun smoother_holds_minor_changes_but_not_major() {
        val s = StatusSmoother(holdMs = 3000)
        assertEquals(HomeStatus.OFF, s.update(HomeStatus.OFF, 0))
        assertEquals(HomeStatus.MOVING, s.update(HomeStatus.MOVING, 100)) // 큰 상태에서 오면 바로
        assertEquals(HomeStatus.MOVING, s.update(HomeStatus.RESTING, 1000))
        assertEquals(HomeStatus.MOVING, s.update(HomeStatus.MOVING, 2000)) // 잠깐 쉬었다 다시 움직임 → 안 바뀜
        assertEquals(HomeStatus.MOVING, s.update(HomeStatus.RESTING, 2500))
        assertEquals(HomeStatus.MOVING, s.update(HomeStatus.RESTING, 5000))
        assertEquals(HomeStatus.RESTING, s.update(HomeStatus.RESTING, 5600)) // 3초 넘게 이어짐
        assertEquals(HomeStatus.SENSOR_PROBLEM, s.update(HomeStatus.SENSOR_PROBLEM, 5700)) // 문제는 바로
        assertEquals(HomeStatus.OFF, s.update(HomeStatus.OFF, 5800))
    }

    /** v0.8.0 '점은 시스템 것 쓰고 예보만': 다른 앱 위 표시 권한이 없어도 시작할 수 있고, 켜지면 '예보만' 상태 */
    @Test fun system_dots_mode_needs_no_overlay_permission() {
        val noPerm = HomeInputs(hasOverlay = false, running = false, systemDots = true)
        assertEquals(HomeStatus.OFF, HomeModel.status(noPerm))
        assertEquals(HomeStatus.FORECAST_ONLY, HomeModel.status(noPerm.copy(running = true)))
        assertEquals(HomeStatus.NO_PERMISSION, HomeModel.status(noPerm.copy(systemDots = false)))
        assertNull(HomeModel.banner(noPerm))
    }

    // v0.9.0 맨 위 토글 카드: 꺼짐 = '시작'(행동이 제목), 켜짐 = '켜져 있어요 · 누르면 정지' + 지금 상태
    @Test fun toggle_card_says_action_and_state() {
        val t0 = HomeModel.toggle(off, HomeModel.status(off))
        assertEquals(ToggleAction.START, t0.action)
        assertEquals("시작", t0.title)
        assertNull(t0.statusTitle)
        assertEquals(ToggleAction.PERMISSION, HomeModel.toggle(off.copy(hasOverlay = false), HomeStatus.NO_PERMISSION).action)
        val t1 = HomeModel.toggle(on, HomeModel.status(on))
        assertEquals(ToggleAction.STOP, t1.action)
        assertEquals("켜져 있어요", t1.title)
        assertEquals(true, t1.sub.contains("누르면 정지"))
        assertEquals(ToggleTone.LIME, t1.tone)
        val t2 = HomeModel.toggle(on.copy(sensorStalled = true), HomeStatus.SENSOR_PROBLEM)
        assertEquals(ToggleAction.STOP, t2.action)
        assertEquals(ToggleTone.PINK, t2.tone)
        assertEquals(true, t2.statusTitle!!.contains("센서"))
        assertEquals(ToggleTone.SKY, HomeModel.toggle(on.copy(resting = true), HomeStatus.RESTING).tone)
    }

    /** v0.11.1 회장 제보: 효과 확인의 점 숨김 탑승은 맨 먼저 크게 알리고 '이번만 점 보이기'를 준다. */
    @Test fun hiddenRideNoticeFirst() {
        val i = HomeInputs(hasOverlay = true, running = true, research = true, showCues = false, notifBlocked = true)
        org.junit.Assert.assertEquals(NoticeKind.HIDDEN_RIDE, HomeModel.notice(i))
        org.junit.Assert.assertEquals(HomeStatus.HIDDEN_COMPARISON, HomeModel.status(i))
        org.junit.Assert.assertNotEquals(NoticeKind.HIDDEN_RIDE, HomeModel.notice(i.copy(showCues = true)))
        org.junit.Assert.assertNotEquals(NoticeKind.HIDDEN_RIDE, HomeModel.notice(i.copy(running = false)))
    }
}
