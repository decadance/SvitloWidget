package app.svitlograf.alert

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.Feed
import app.svitlograf.model.Interval
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class LivePlannerTest {
    @Test fun nothingIsShownUntilTheCountdownIsSwitchedOn() {
        prefs.liveCountdown = false

        assertTrue(countdowns(feed(), at(13, 50)).isEmpty())
    }

    @Test fun anOutageInsideTheLeadTimeGetsACountdown() {
        val countdown = countdowns(feed(), at(13, 50)).single()

        assertIs<LivePhase.Before>(countdown.phase)
        assertEquals(1, countdown.schedule.firstPlaceId)
    }

    @Test fun anOutageUnderWayCountsDownToItsEnd() {
        val countdown = countdowns(feed(), at(15)).single()

        assertIs<LivePhase.During>(countdown.phase)
        assertEquals(at(18), countdown.phase.target)
    }

    @Test fun nothingIsShownFarFromAnOutage() {
        assertTrue(countdowns(feed(), at(10)).isEmpty())
    }

    @Test fun onlySchedulesWithRemindersCountDown() {
        prefs.updatePlace(prefs.places.first().copy(notifyBefore = false))

        assertTrue(countdowns(feed(), at(13, 50)).isEmpty())
    }

    @Test fun anEmergencyRegionHasNoCountdown() {
        val emergency = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)), emergency = true)

        assertTrue(countdowns(emergency, at(13, 50)).isEmpty())
    }

    @Test fun aMissingFeedHasNoCountdown() {
        assertTrue(countdowns(feed = null, at(13, 50)).isEmpty())
    }

    @Test fun aHiddenOutageStaysHiddenButTheNextOneShows() {
        prefs.setLiveDismissed("${REGION}_$GROUP", ScheduleCalculator.epochMillis(at(14)))

        val twoOutages = ScheduleFixtures.feed(listOf(day(TODAY, 28..35, 40..43)))

        assertTrue(countdowns(twoOutages, at(15)).isEmpty())
        assertEquals(
            1,
            countdowns(twoOutages, at(19, 50)).size,
        )
    }

    @Test fun theDebugOutageReplacesTheScheduleAndTheEmergency() {
        val emergency = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)), emergency = true)
        val fake = Interval(at(10, 2), at(10, 7))

        val countdown = countdowns(emergency, at(10), fake).single()

        assertEquals(at(10, 2), countdown.phase.target)
    }

    @Test fun placesOnTheSameScheduleShareACountdown() {
        prefs.updatePlace(prefs.addPlace("Work").copy(region = REGION, group = GROUP))

        val shared = countdowns(feed(), at(13, 50))

        assertEquals(1, shared.size)
        assertEquals(2, shared.single().schedule.places.size)
    }

    private val prefs = PreferenceStorage(MapSettings())

    init {
        prefs.updatePlace(prefs.places.first().copy(name = "Home", region = REGION, group = GROUP))
        prefs.liveCountdown = true
    }

    private fun countdowns(feed: Feed?, now: LocalDateTime, debug: Interval? = null) =
        LivePlanner.countdowns(prefs, feed, now, debug)

    private fun feed() = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)))

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = TODAY.atTime(hour, minute)
}
