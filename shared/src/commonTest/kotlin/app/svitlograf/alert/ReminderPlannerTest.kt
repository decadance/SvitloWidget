package app.svitlograf.alert

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Feed
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class ReminderPlannerTest {
    @Test fun nextOutageStartSkipsOutagesThatStarted() {
        val feed = feed(day(TODAY, 28..35, 40..43))

        assertEquals(at(14), ReminderPlanner.nextOutageStart(feed, schedule(), at(13)))
        assertEquals(at(20), ReminderPlanner.nextOutageStart(feed, schedule(), at(14)))
        assertEquals(at(20), ReminderPlanner.nextOutageStart(feed, schedule(), at(15)))
        assertEquals(
            TOMORROW.atTime(6, 0),
            ReminderPlanner.nextOutageStart(feed, schedule(), at(20)),
        )
        assertNull(ReminderPlanner.nextOutageStart(feed, schedule(), TOMORROW.atTime(6, 0)))
    }

    @Test fun nextOutageStartIsNoneInAnEmergency() {
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)), emergency = true)

        assertNull(ReminderPlanner.nextOutageStart(feed, schedule(), at(10)))
    }

    @Test fun nextOutageStartIsNoneWithoutTheRegionOrFeed() {
        assertNull(ReminderPlanner.nextOutageStart(null, schedule(), at(10)))
        assertNull(ReminderPlanner.nextOutageStart(Feed(emptyList()), schedule(), at(10)))
    }

    @Test fun findOutageMatchesByStartMillis() {
        val feed = feed(day(TODAY, 28..35, 40..43))
        val places = listOf(ScheduleFixtures.home())

        val outage = ReminderPlanner.findOutage(places, feed, schedule().key, millis(20))

        assertNotNull(outage)
        assertEquals(at(20), outage.interval.start)
        assertEquals(at(22), outage.interval.end)
        assertEquals(schedule().key, outage.schedule.key)
        assertNull(ReminderPlanner.findOutage(places, feed, schedule().key, millis(20, 30)))
    }

    @Test fun findOutageIsNoneForAnUnknownOrUnwantedSchedule() {
        val feed = feed(day(TODAY, 28..35))
        val home = ScheduleFixtures.home()

        assertNull(ReminderPlanner.findOutage(listOf(home), feed, "other_1.1", millis(14)))
        assertNull(ReminderPlanner.findOutage(listOf(home), null, schedule().key, millis(14)))
        assertNull(
            ReminderPlanner.findOutage(
                listOf(home.copy(notifyBefore = false)),
                feed,
                schedule().key,
                millis(14),
            ),
        )
    }

    @Test fun minutesLeftCountsTheMinuteInProgress() {
        val start = at(14)

        assertEquals(11L, ReminderPlanner.minutesLeft(at(13, 50), start, leadMinutes = 15))
        assertEquals(2L, ReminderPlanner.minutesLeft(at(13, 59), start, leadMinutes = 15))
    }

    @Test fun minutesLeftIsOneWhenTheOutageStartedOrIsStartingNow() {
        val start = at(14)

        assertEquals(1L, ReminderPlanner.minutesLeft(start, start, leadMinutes = 15))
        assertEquals(1L, ReminderPlanner.minutesLeft(at(14, 5), start, leadMinutes = 15))
    }

    @Test fun minutesLeftIsCappedAtTheLeadTime() {
        assertEquals(15L, ReminderPlanner.minutesLeft(at(13, 30), at(14), leadMinutes = 15))
    }

    @Test fun upcomingRemindsEachOutageAheadInOrder() {
        val reminders = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 10)

        assertEquals(
            listOf(millis(13, 45), millis(19, 45), tomorrowMillis(5, 45)),
            reminders.map { it.fireAtMs },
        )
        val first = reminders.first()
        assertEquals("remind_${REGION}_${GROUP}_${millis(14)}", first.id)
        assertEquals(15, first.minutesLeft)
        assertEquals("14:00", first.start)
        assertEquals("18:00", first.end)
        assertEquals(GROUP, first.label.group)
        assertEquals(1, first.placeId)
    }

    @Test fun upcomingLeavesOutRemindersAlreadyDue() {
        val reminders = ReminderPlanner.upcoming(prefs, feed(), at(13, 50), limit = 10)

        assertEquals(listOf(millis(19, 45), tomorrowMillis(5, 45)), reminders.map { it.fireAtMs })
    }

    @Test fun upcomingLeavesOutTheOutageRemindedAbout() {
        prefs.setLastReminded("${REGION}_$GROUP", millis(14))

        val reminders = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 10)

        assertEquals(listOf(millis(19, 45), tomorrowMillis(5, 45)), reminders.map { it.fireAtMs })
    }

    @Test fun upcomingKeepsTheSoonestOnesWithinTheLimit() {
        val reminders = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 2)

        assertEquals(listOf(millis(13, 45), millis(19, 45)), reminders.map { it.fireAtMs })
    }

    @Test fun upcomingFollowsTheLeadTime() {
        prefs.minutesBefore = 30

        val first = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 1).single()

        assertEquals(millis(13, 30), first.fireAtMs)
        assertEquals(30, first.minutesLeft)
    }

    @Test fun upcomingIdsAreStable() {
        val before = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 10).map { it.id }
        val later = ReminderPlanner.upcoming(prefs, feed(), at(14, 5), limit = 10).map { it.id }

        assertEquals(before.drop(1), later)
    }

    @Test fun upcomingIsEmptyInAnEmergencyOrWithoutWantedReminders() {
        val emergency = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)), emergency = true)

        assertTrue(ReminderPlanner.upcoming(prefs, emergency, at(9), limit = 10).isEmpty())
        assertTrue(ReminderPlanner.upcoming(prefs, null, at(9), limit = 10).isEmpty())

        prefs.updatePlace(prefs.places.first().copy(notifyBefore = false))
        assertTrue(ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 10).isEmpty())
    }

    @Test fun upcomingNamesAllTheAddressesOfASharedSchedule() {
        prefs.updatePlace(prefs.addPlace("Work").copy(region = REGION, group = GROUP))

        val first = ReminderPlanner.upcoming(prefs, feed(), at(9), limit = 1).single()

        assertTrue(first.label.manyPlaces)
        assertEquals(2, first.label.places.size)
        assertEquals(1, first.placeId)
    }

    private val prefs = PreferenceStorage(MapSettings())

    init {
        prefs.updatePlace(prefs.places.first().copy(name = "Home", region = REGION, group = GROUP))
    }

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = TODAY.atTime(hour, minute)

    private fun millis(hour: Int, minute: Int = 0): Long =
        ScheduleCalculator.epochMillis(at(hour, minute))

    private fun tomorrowMillis(hour: Int, minute: Int = 0): Long =
        ScheduleCalculator.epochMillis(TOMORROW.atTime(hour, minute))

    private fun schedule(): FollowedSchedule =
        FollowedSchedule.from(listOf(ScheduleFixtures.home())).single()

    private fun feed(today: DaySlots = day(TODAY, 28..35, 40..43)) =
        ScheduleFixtures.feed(listOf(today, day(TOMORROW, 12..19)))
}
