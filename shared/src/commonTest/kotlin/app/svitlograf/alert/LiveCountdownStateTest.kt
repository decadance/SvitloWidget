package app.svitlograf.alert

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Interval
import app.svitlograf.schedule.ScheduleCalculator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class LiveCountdownStateTest {
    @Test fun anOutageAheadCountsDownToItsStart() {
        val state = state(LivePhase.Before(Interval(at(14), at(18))))

        assertTrue(state.before)
        assertEquals("14:00", state.startTime)
        assertEquals("18:00", state.endTime)
        assertEquals(ScheduleCalculator.epochMillis(at(14)), state.startMs)
        assertEquals(ScheduleCalculator.epochMillis(at(18)), state.endMs)
    }

    @Test fun theTrackBeginsAtTheStartOfTheLeadTime() {
        val state = state(LivePhase.Before(Interval(at(14), at(18))), leadMinutes = 30)

        assertEquals(ScheduleCalculator.epochMillis(at(13, 30)), state.trackStartMs)
    }

    @Test fun anOutageUnderWayIsNotBefore() {
        val state = state(LivePhase.During(Interval(at(14), at(18))))

        assertFalse(state.before)
        assertEquals("${REGION}_2.1", state.scheduleKey)
        assertEquals(1, state.placeId)
    }

    @Test fun anOutageEndingAtMidnightEndsAtTwentyFourHundred() {
        val state = state(LivePhase.During(Interval(at(22), TOMORROW.atTime(0, 0))))

        assertEquals("22:00", state.startTime)
        assertEquals("24:00", state.endTime)
    }

    @Test fun theLabelNamesTheSchedulesAddresses() {
        val label = state(LivePhase.Before(Interval(at(14), at(18))), manyPlaces = true).label

        assertTrue(label.manyPlaces)
        assertEquals("2.1", label.group)
        assertEquals(listOf("Home"), label.places.map { it.name })
    }

    private fun state(
        phase: LivePhase,
        leadMinutes: Int = 15,
        manyPlaces: Boolean = false,
    ): LiveCountdownState {
        val schedule = FollowedSchedule(
            key = "${REGION}_2.1",
            region = REGION,
            group = "2.1",
            places = listOf(ScheduleFixtures.home()),
        )
        val countdown = LivePlanner.Countdown(schedule, phase)

        return LiveCountdownState.of(countdown, leadMinutes, manyPlaces)
    }

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = TODAY.atTime(hour, minute)
}
