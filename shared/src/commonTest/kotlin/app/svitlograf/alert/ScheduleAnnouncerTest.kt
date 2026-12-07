package app.svitlograf.alert

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.DAY_AFTER
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.ScheduleChange
import app.svitlograf.storage.PreferenceStorage
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ScheduleAnnouncerTest {
    @Test fun firstSightAnnouncesNothingButRemembersTheDays() {
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 28..35), day(TOMORROW, 12..19)))

        val announcements = announcer.announce(feed, TODAY)

        assertTrue(announcements.isEmpty())
        val seen = prefs.seen(REGION, GROUP)
        assertEquals(setOf(TODAY, TOMORROW), seen?.keys)
        assertEquals(day(TOMORROW, 12..19).signature, seen?.get(TOMORROW))
    }

    @Test fun aNewTomorrowIsAnnouncedAsOnlyNewDays() {
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 28..35), day(TOMORROW, 12..19)))

        val announcement = assertIs<Announcement.ScheduleChanged>(
            announcer.announce(feed, TODAY).single(),
        )

        assertEquals(listOf<ScheduleChange>(ScheduleChange.NewDay(TOMORROW)), announcement.changes)
        assertTrue(announcement.onlyNewDays)
        assertEquals(1, announcement.placeId)
        assertFalse(announcement.manyPlaces)
    }

    @Test fun aChangedTodayIsNotOnlyNewDays() {
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 30..37)))

        val announcement = assertIs<Announcement.ScheduleChanged>(
            announcer.announce(feed, TODAY).single(),
        )

        assertEquals(listOf<ScheduleChange>(ScheduleChange.DayChanged(TODAY)), announcement.changes)
        assertFalse(announcement.onlyNewDays)
    }

    @Test fun anUnchangedFeedAnnouncesNothing() {
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 28..35), day(TOMORROW)))
        announcer.announce(feed, TODAY)

        assertTrue(announcer.announce(feed, TODAY).isEmpty())
    }

    @Test fun nobodyWantingChangesGetsNoneButTheDaysStillMoveOn() {
        prefs.updatePlace(prefs.places.first().copy(notifyChanges = false))
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 30..37)))

        val announcements = announcer.announce(feed, TODAY)

        assertTrue(announcements.isEmpty())
        assertEquals(day(TODAY, 30..37).signature, prefs.seen(REGION, GROUP)?.get(TODAY))
    }

    @Test fun oneWantingPlaceIsEnoughForPlacesSharingTheSchedule() {
        prefs.updatePlace(prefs.places.first().copy(notifyChanges = false))
        prefs.addPlace("Work").let { prefs.updatePlace(it.copy(region = REGION, group = GROUP)) }
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)

        val announcement = assertIs<Announcement.ScheduleChanged>(
            announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 30..37))), TODAY).single(),
        )

        assertTrue(announcement.manyPlaces)
        assertEquals(2, announcement.label.places.size)
        assertEquals(GROUP, announcement.label.group)
        assertEquals(1, announcement.placeId)
    }

    @Test fun anUnknownRegionAnnouncesNothingAndLeavesTheDaysAlone() {
        val feed = ScheduleFixtures.feed(listOf(day(TODAY)))
        prefs.updatePlace(prefs.places.first().copy(region = "kyiv"))

        assertTrue(announcer.announce(feed, TODAY).isEmpty())
        assertNull(prefs.seen("kyiv", GROUP))
    }

    @Test fun anEmergencyFlipIsAnnouncedOnce() {
        val days = listOf(day(TODAY, 28..35))
        announcer.announce(ScheduleFixtures.feed(days), TODAY)
        val emergency = ScheduleFixtures.feed(days, emergency = true)

        val first = announcer.announce(emergency, TODAY)

        val announcement = assertIs<Announcement.Emergency>(first.single())
        assertTrue(announcement.on)
        assertEquals(REGION, announcement.region.id)
        assertTrue(announcer.announce(emergency, TODAY).isEmpty())

        val over = assertIs<Announcement.Emergency>(
            announcer.announce(ScheduleFixtures.feed(days), TODAY).single(),
        )
        assertFalse(over.on)
    }

    @Test fun emergenciesAreSkippedWhenNobodyWantsChanges() {
        prefs.updatePlace(prefs.places.first().copy(notifyChanges = false))
        val days = listOf(day(TODAY, 28..35))
        announcer.announce(ScheduleFixtures.feed(days), TODAY)

        val emergency = ScheduleFixtures.feed(days, emergency = true)

        assertTrue(announcer.announce(emergency, TODAY).isEmpty())
    }

    @Test fun scheduleChangesComeBeforeEmergencies() {
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)
        val feed = ScheduleFixtures.feed(listOf(day(TODAY, 30..37)), emergency = true)

        val announcements = announcer.announce(feed, TODAY)

        assertIs<Announcement.ScheduleChanged>(announcements[0])
        assertIs<Announcement.Emergency>(announcements[1])
        assertEquals(2, announcements.size)
    }

    @Test fun daysTellTodayTomorrowAndTheOutages() {
        announcer.announce(ScheduleFixtures.feed(listOf(day(TODAY, 28..35))), TODAY)
        val feed = ScheduleFixtures.feed(
            listOf(day(TODAY, 28..35, 40..43), day(TOMORROW), day(DAY_AFTER, 12..19)),
        )
        val announcement = assertIs<Announcement.ScheduleChanged>(
            announcer.announce(feed, TODAY).single(),
        )

        val days = announcement.days(TODAY)

        assertEquals(3, days.size)
        val (today, tomorrow, later) = days
        assertTrue(today.changed)
        assertEquals(RelativeDay.TODAY, today.relative)
        assertEquals("14:00–18:00, 20:00–22:00", today.outages)
        assertEquals(listOf(2026, 11, 4), listOf(today.year, today.month, today.dayOfMonth))
        assertFalse(tomorrow.changed)
        assertEquals(RelativeDay.TOMORROW, tomorrow.relative)
        assertNull(tomorrow.outages)
        assertEquals(RelativeDay.OTHER, later.relative)
        assertEquals("06:00–10:00", later.outages)
        assertEquals(6, later.dayOfMonth)
    }

    private val prefs = PreferenceStorage(MapSettings())
    private val announcer = ScheduleAnnouncer(prefs)

    init {
        prefs.updatePlace(prefs.places.first().copy(name = "Home", region = REGION, group = GROUP))
    }
}
