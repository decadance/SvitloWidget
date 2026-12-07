package app.svitlograf.ui.status

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.schedule.ScheduleCalculator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class StatusTimelineTest {
    @Test fun momentsHoldEachSwitchTheMidnightsAndTheExpiries() {
        val input = input(
            listOf(day(TODAY, 28..35), day(TOMORROW, 12..19)),
            fetchedAt = at(9, 30),
            checkedAt = at(9, 40),
        )

        val moments = StatusTimeline.moments(input)

        assertEquals(
            listOf(
                at(10),
                at(10, 30),
                at(10, 40),
                at(14),
                at(18),
                TOMORROW.atTime(0, 0, 5),
                TOMORROW.atTime(6, 0),
                TOMORROW.atTime(10, 0),
                LocalDate(2026, 11, 6).atTime(0, 0, 5),
            ),
            moments,
        )
    }

    @Test fun aSwitchAtMidnightIsAMomentOfItsOwn() {
        val input = input(listOf(day(TODAY, 44..47), day(TOMORROW)))

        val moments = StatusTimeline.moments(input)

        assertTrue(TOMORROW.atTime(0, 0) in moments)
        assertTrue(TOMORROW.atTime(0, 0, 5) in moments)
    }

    @Test fun expiriesAlreadyPassedAreLeftOut() {
        val input = input(listOf(day(TODAY)), fetchedAt = at(7), checkedAt = at(8))

        val moments = StatusTimeline.moments(input)

        assertEquals(
            listOf(at(10), TOMORROW.atTime(0, 0, 5), LocalDate(2026, 11, 6).atTime(0, 0, 5)),
            moments,
        )
    }

    @Test fun aMomentTwoThingsShareIsListedOnce() {
        val input = input(listOf(day(TODAY, 28..35)), fetchedAt = at(13), checkedAt = null)

        val moments = StatusTimeline.moments(input)

        assertEquals(1, moments.count { it == at(14) })
        assertEquals(moments.sorted(), moments)
    }

    @Test fun anAddressWithoutAGroupOnlyHasTheMidnights() {
        val input = StatusInput(
            place = Place(1, "Home", null, null),
            region = ScheduleFixtures.region(listOf(day(TODAY, 28..35))),
            manyPlaces = false,
            fetchedAtMs = 0,
            channel = null,
            now = at(10),
        )

        assertEquals(
            listOf(at(10), TOMORROW.atTime(0, 0, 5), LocalDate(2026, 11, 6).atTime(0, 0, 5)),
            StatusTimeline.moments(input),
        )
    }

    @Test fun momentsAreCapped() {
        val everyOtherSlot = (0 until DaySlots.SLOTS step 2).map { it..it }.toTypedArray()
        val input = input(
            listOf(day(TODAY, *everyOtherSlot), day(TOMORROW, *everyOtherSlot)),
            now = at(0, 10),
        )

        val moments = StatusTimeline.moments(input)

        assertEquals(StatusTimeline.MAX_ENTRIES, moments.size)
        assertEquals(at(0, 10), moments.first())
        assertEquals(moments.sorted(), moments)
    }

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = TODAY.atTime(hour, minute)

    private fun input(
        days: List<DaySlots>,
        now: LocalDateTime = at(10),
        fetchedAt: LocalDateTime? = null,
        checkedAt: LocalDateTime? = null,
    ) = StatusInput(
        place = ScheduleFixtures.home(),
        region = ScheduleFixtures.region(days),
        manyPlaces = false,
        fetchedAtMs = fetchedAt?.let(ScheduleCalculator::epochMillis) ?: 0,
        channel = checkedAt?.let(::channel),
        now = now,
    )

    private fun channel(checkedAt: LocalDateTime) = ChannelState(
        name = "svitlobot_x",
        title = "SvitloBot",
        checkedAt = ScheduleCalculator.epochMillis(checkedAt),
        on = true,
        since = null,
        region = null,
        group = null,
        candidates = emptyList(),
        error = null,
    )
}
