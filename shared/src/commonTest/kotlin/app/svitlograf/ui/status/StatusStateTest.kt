package app.svitlograf.ui.status

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.Region
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.status.StatusState.Day
import app.svitlograf.ui.status.StatusState.Idle
import app.svitlograf.ui.status.StatusState.UpcomingLabel
import app.svitlograf.ui.status.StatusState.UpcomingNote
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class StatusStateTest {
    @Test fun onWithTheNextOffToday() {
        val state = create(listOf(day(TODAY, 28..35)), now = at(10))

        assertEquals(Power.ON, state.power)
        val next = assertNotNull(state.nextSwitch)
        assertEquals("14:00", next.time)
        assertFalse(next.tomorrow)
        assertFalse(next.powerReturns)
        assertEquals(ScheduleCalculator.epochMillis(at(14)), next.atMs)
        assertNull(state.idle)
        assertTrue(state.configured)
    }

    @Test fun offUntilMidnightReadsTwentyFourHundredOfToday() {
        val state = create(listOf(day(TODAY, 44..47), day(TOMORROW)), now = at(22, 30))

        assertEquals(Power.OFF, state.power)
        val next = assertNotNull(state.nextSwitch)
        assertEquals("24:00", next.time)
        assertFalse(next.tomorrow)
        assertTrue(next.powerReturns)
    }

    @Test fun theNextSwitchKnowsSinceWhenTheStateBegan() {
        val days = listOf(day(TODAY, 28..35))

        // On since the start of the day: yesterday is unknown.
        val on = assertNotNull(create(days, now = at(10)).nextSwitch)
        assertEquals(ScheduleCalculator.epochMillis(at(0)), on.sinceMs)
        // Off since 14:00.
        val off = assertNotNull(create(days, now = at(15)).nextSwitch)
        assertEquals(ScheduleCalculator.epochMillis(at(14)), off.sinceMs)
    }

    @Test fun aSwitchTomorrowIsMarkedTomorrow() {
        val state = create(listOf(day(TODAY), day(TOMORROW, 12..19)), now = at(10))

        val next = assertNotNull(state.nextSwitch)
        assertEquals("06:00", next.time)
        assertTrue(next.tomorrow)
    }

    @Test fun timeAndPlaceAreThoseOfTheInput() {
        val state = create(listOf(day(TODAY)), now = at(10, 30))

        assertEquals(ScheduleCalculator.epochMillis(at(10, 30)), state.atMs)
        assertEquals(630, state.nowMinute)
        assertEquals(1, state.placeId)
    }

    @Test fun theSameInputGivesAnEqualState() {
        val days = listOf(day(TODAY, 28..35), day(TOMORROW, 12..19))

        assertEquals(create(days, now = at(10)), create(days, now = at(10)))
        assertTrue(create(days, now = at(10)) != create(days, now = at(15)))
    }

    @Test fun anAddressWithoutAGroupNeedsSetup() {
        val input = input(
            listOf(day(TODAY)),
            place = ScheduleFixtures.home(group = null),
            region = ScheduleFixtures.region(listOf(day(TODAY)), emergency = true),
        )

        val state = StatusState.create(input)

        assertFalse(state.configured)
        assertEquals(Idle.SETUP, state.idle)
        assertFalse(state.emergency)
    }

    @Test fun beforeTheFirstFetchThereIsNothingToShow() {
        val input = StatusInput(ScheduleFixtures.home(), null, false, 0, null, at(10))

        val state = StatusState.create(input)

        assertEquals(Idle.SETUP, state.idle)
        assertEquals(Power.UNKNOWN, state.power)
        assertNull(state.updated)
        assertTrue(state.days.isEmpty())
    }

    @Test fun aFreshFeedWithoutTodayIsNotPublished() {
        val state = create(listOf(day(TOMORROW)), now = at(10))

        assertEquals(Power.UNKNOWN, state.power)
        assertEquals(Idle.NOT_PUBLISHED, state.idle)
    }

    @Test fun aStaleFeedWithoutTodayAsksForARefresh() {
        val old = create(listOf(day(TOMORROW)), now = at(10), fetchedAt = at(7))
        val never = create(listOf(day(TOMORROW)), now = at(10), fetchedAt = null)

        assertEquals(Idle.TAP_REFRESH, old.idle)
        assertEquals(Idle.TAP_REFRESH, never.idle)
    }

    @Test fun powerOnWithoutTomorrowHasNoMoreOutagesToday() {
        val state = create(listOf(day(TODAY, 0..3)), now = at(10))

        assertEquals(Idle.NO_MORE_TODAY, state.idle)
    }

    @Test fun powerOffWithoutTomorrowLastsUntilTheEndOfTheDay() {
        val state = create(listOf(day(TODAY, 40..47)), now = at(21))

        assertEquals(Power.OFF, state.power)
        assertEquals(Idle.UNTIL_EOD, state.idle)
    }

    @Test fun twoDaysWithoutASwitchHaveNoChange() {
        val state = create(listOf(day(TODAY), day(TOMORROW)), now = at(10))

        assertEquals(Idle.NO_CHANGE, state.idle)
    }

    @Test fun theFetchIsStaleAfterAnHour() {
        val fresh = create(listOf(day(TODAY)), now = at(10), fetchedAt = at(9, 1))
        val exactly = create(listOf(day(TODAY)), now = at(10), fetchedAt = at(9))
        val never = create(listOf(day(TODAY)), now = at(10), fetchedAt = null)

        assertEquals("09:01", fresh.updated?.time)
        assertFalse(assertNotNull(fresh.updated).stale)
        assertTrue(assertNotNull(exactly.updated).stale)
        assertNull(never.updated)
    }

    @Test fun anEmergencyShowsForAConfiguredAddress() {
        val region = ScheduleFixtures.region(listOf(day(TODAY)), emergency = true)

        val state = StatusState.create(input(listOf(day(TODAY)), region = region))

        assertTrue(state.emergency)
    }

    @Test fun theTitleNamesTheAddressWhenThereAreSeveral() {
        val several = StatusState.create(input(listOf(day(TODAY)), manyPlaces = true))
        val single = StatusState.create(input(listOf(day(TODAY))))

        assertEquals("Home", several.title.placeName)
        assertEquals(GROUP, several.title.group)
        assertTrue(several.title.manyPlaces)
        assertFalse(single.title.manyPlaces)
    }

    @Test fun aFreshFactThatMatchesTheScheduleIsKnown() {
        val channel = channel(on = true, since = at(8, 30), checkedAt = at(9, 50))

        val fact = assertNotNull(create(listOf(day(TODAY)), at(10), channel = channel).fact)

        assertTrue(fact.known)
        assertTrue(fact.on)
        assertEquals(90, fact.elapsedMinutes)
        assertFalse(fact.mismatch)
    }

    @Test fun aFactAgainstTheScheduleIsAMismatch() {
        val channel = channel(on = false, since = at(9, 40), checkedAt = at(9, 50))

        val fact = assertNotNull(create(listOf(day(TODAY)), at(10), channel = channel).fact)

        assertTrue(fact.known)
        assertFalse(fact.on)
        assertTrue(fact.mismatch)
    }

    @Test fun anOldReadIsNotKnown() {
        val channel = channel(on = true, since = at(6), checkedAt = at(8, 59))

        val fact = assertNotNull(create(listOf(day(TODAY)), at(10), channel = channel).fact)

        assertFalse(fact.known)
        assertFalse(fact.mismatch)
    }

    @Test fun aChannelWithoutAPowerPostIsNotKnown() {
        val channel = channel(on = null, since = null, checkedAt = at(9, 50))

        val fact = assertNotNull(create(listOf(day(TODAY)), at(10), channel = channel).fact)

        assertFalse(fact.known)
    }

    @Test fun anUnknownScheduleCannotBeContradicted() {
        val channel = channel(on = false, since = at(9, 40), checkedAt = at(9, 50))

        val fact = assertNotNull(create(listOf(day(TOMORROW)), at(10), channel = channel).fact)

        assertTrue(fact.known)
        assertFalse(fact.mismatch)
    }

    @Test fun thePowerPostIsNeverFromTheFuture() {
        val channel = channel(on = true, since = at(10, 5), checkedAt = at(9, 55))

        val fact = assertNotNull(create(listOf(day(TODAY)), at(10), channel = channel).fact)

        assertEquals(0, fact.elapsedMinutes)
    }

    @Test fun thereIsNoFactWithoutAChannelOrASchedule() {
        val channel = channel(on = true, since = at(8, 30), checkedAt = at(9, 50))
        val unconfigured = StatusInput(
            ScheduleFixtures.home(group = null),
            ScheduleFixtures.region(listOf(day(TODAY))),
            false,
            ScheduleCalculator.epochMillis(at(9, 50)),
            channel,
            at(10),
        )

        assertNull(create(listOf(day(TODAY)), at(10)).fact)
        assertNull(StatusState.create(unconfigured).fact)
    }

    @Test fun dayLinesTotalThePowerOnlyForDaysWithOutages() {
        val state = create(listOf(day(TODAY, 28..35), day(TOMORROW)), now = at(10))

        assertEquals(listOf(Day.TODAY, Day.TOMORROW), state.days.map { it.day })
        assertEquals("14:00–18:00", state.days[0].outages)
        assertEquals(40 * DaySlots.SLOT_MINUTES, state.days[0].powerMinutes)
        assertNull(state.days[1].outages)
        assertNull(state.days[1].powerMinutes)
    }

    @Test fun theTimelineHoldsTheSlotsOfTheKnownDays() {
        val state = create(listOf(day(TODAY, 28..35)), now = at(10))

        assertEquals(listOf(Day.TODAY), state.timeline.map { it.day })
        assertEquals(DaySlots.SLOTS, state.timeline.single().off.size)
        assertTrue(state.timeline.single().off[28])
        assertFalse(state.timeline.single().off[36])
    }

    @Test fun theOutageInProgressIsTheNowRow() {
        val state = create(listOf(day(TODAY, 28..35)), now = at(15))

        val rows = state.upcoming
        assertEquals(UpcomingLabel.NOW, rows[0].label)
        assertEquals("14:00–18:00", rows[0].time)
        assertEquals(240, rows[0].durationMinutes)
        assertNull(rows[0].note)
        assertEquals(UpcomingNote.NO_SCHEDULE_YET, rows[1].note)
        assertEquals(UpcomingLabel.TOMORROW, rows[1].label)
        assertEquals(2, rows.size)
    }

    @Test fun whenNothingIsLeftTodayTheListSaysSo() {
        val state = create(listOf(day(TODAY, 28..35), day(TOMORROW)), now = at(19))

        assertEquals(
            listOf(UpcomingNote.NO_MORE, UpcomingNote.NO_OUTAGES),
            state.upcoming.map { it.note },
        )
        assertEquals(
            listOf(UpcomingLabel.TODAY, UpcomingLabel.TOMORROW),
            state.upcoming.map { it.label },
        )
    }

    @Test fun laterOutagesAreLabelledByTheirDay() {
        val state = create(listOf(day(TODAY, 28..35), day(TOMORROW, 12..19)), now = at(10))

        assertEquals(
            listOf(UpcomingLabel.TODAY, UpcomingLabel.TOMORROW),
            state.upcoming.map { it.label },
        )
        assertEquals("06:00–10:00", state.upcoming[1].time)
        assertEquals(240, state.upcoming[1].durationMinutes)
    }

    @Test fun theUpcomingListIsCappedAtNine() {
        val outages = (0 until DaySlots.SLOTS step 2).map { it..it }.toTypedArray()

        val state = create(listOf(day(TODAY, *outages)), now = at(0, 10))

        assertEquals(StatusState.MAX_UPCOMING, state.upcoming.size)
    }

    @Test fun loadReadsTheSelectedAddressForNoId() {
        val prefs = PreferenceStorage(MapSettings())
        prefs.updatePlace(prefs.places.first().copy(name = "Home", region = REGION, group = GROUP))
        val work = prefs.addPlace("Work").copy(region = REGION, group = GROUP)
        prefs.updatePlace(work)
        prefs.selectedPlace = work.id
        prefs.fetchedAt = 42
        val storage = ScheduleFixtures.storageWith(ScheduleFixtures.feed(listOf(day(TODAY))))

        val selected = StatusInput.load(prefs, storage, placeId = 0, now = at(10))
        val named = StatusInput.load(prefs, storage, placeId = 1, now = at(10))
        val unknown = StatusInput.load(prefs, storage, placeId = 99, now = at(10))

        assertEquals(work.id, selected.place?.id)
        assertEquals(1, named.place?.id)
        assertEquals(1, unknown.place?.id)
        assertEquals(REGION, selected.region?.id)
        assertTrue(selected.manyPlaces)
        assertEquals(42L, selected.fetchedAtMs)
        assertNull(selected.channel)
    }

    private fun at(hour: Int, minute: Int = 0, date: LocalDate = TODAY): LocalDateTime =
        date.atTime(hour, minute)

    private fun input(
        days: List<DaySlots>,
        place: Place? = ScheduleFixtures.home(),
        region: Region? = ScheduleFixtures.region(days),
        manyPlaces: Boolean = false,
        now: LocalDateTime = at(10),
    ) = StatusInput(
        place = place,
        region = region,
        manyPlaces = manyPlaces,
        fetchedAtMs = ScheduleCalculator.epochMillis(at(9, 50)),
        channel = null,
        now = now,
    )

    private fun create(
        days: List<DaySlots>,
        now: LocalDateTime,
        fetchedAt: LocalDateTime? = at(9, 50),
        channel: ChannelState? = null,
    ): StatusState = StatusState.create(
        StatusInput(
            place = ScheduleFixtures.home(),
            region = ScheduleFixtures.region(days),
            manyPlaces = false,
            fetchedAtMs = fetchedAt?.let(ScheduleCalculator::epochMillis) ?: 0,
            channel = channel,
            now = now,
        ),
    )

    private fun channel(on: Boolean?, since: LocalDateTime?, checkedAt: LocalDateTime) =
        ChannelState(
            name = "svitlobot_x",
            title = "SvitloBot",
            checkedAt = ScheduleCalculator.epochMillis(checkedAt),
            on = on,
            since = since,
            region = null,
            group = null,
            candidates = emptyList(),
            error = null,
        )
}
