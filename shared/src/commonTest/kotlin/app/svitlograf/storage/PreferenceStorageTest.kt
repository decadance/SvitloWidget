package app.svitlograf.storage

import app.svitlograf.model.ChannelState
import app.svitlograf.model.Interval
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetSizeClass
import com.russhwolf.settings.MapSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

class PreferenceStorageTest {
    @Test fun placesWrittenByTheOldCodeAreRead() {
        settings.putString(
            "places",
            """[{"id":2,"name":"Home","region":"odeska-oblast","group":"2.1",""" +
                """"notifyChanges":false,"notifyBefore":true},""" +
                """{"id":3,"name":"","region":null,"group":null,"notifyChanges":true,""" +
                """"notifyBefore":true}]""",
        )

        val places = PreferenceStorage(settings).places

        val home = Place(2, "Home", "odeska-oblast", "2.1", notifyChanges = false)
        assertEquals(listOf(home, Place(3, "", null, null)), places)
    }

    @Test fun placesRoundTripWithNullsAndFlags() {
        val prefs = PreferenceStorage(settings)
        val place = prefs.addPlace(name = "Work").copy(region = "kyiv", notifyBefore = false)

        prefs.updatePlace(place)

        assertEquals(place, PreferenceStorage(settings).place(place.id))
    }

    @Test fun placeKeepsItsChannel() {
        val prefs = PreferenceStorage(settings)
        val place = prefs.addPlace(name = "Home").copy(channel = "svitlobot_x")

        prefs.updatePlace(place)

        assertEquals("svitlobot_x", PreferenceStorage(settings).place(place.id)?.channel)
    }

    @Test fun placeWrittenWithoutAChannelHasNone() {
        settings.putString(
            "places",
            """[{"id":1,"name":"","region":null,"group":null,"notifyChanges":true,""" +
                """"notifyBefore":true}]""",
        )

        assertNull(PreferenceStorage(settings).places.single().channel)
    }

    @Test fun channelStateIsStoredUnderItsName() {
        val prefs = PreferenceStorage(settings)
        val state = ChannelState.failed("svitlobot_x", error = "HTTP 404")

        prefs.setChannelState(state)

        assertNotNull(settings.getStringOrNull("sb_svitlobot_x"))
        assertEquals(state, prefs.channelState("svitlobot_x"))
        assertNull(prefs.channelState("svitlobot_y"))
    }

    @Test fun freshStorageHasOneEmptyPlace() {
        val place = PreferenceStorage(settings).places.single()

        assertFalse(place.configured)
    }

    @Test fun reminderCodesMigrateFromTheLegacyKeyOnce() {
        settings.putString("reminder_codes", "legacy")
        var reads = 0
        val legacy = { key: String ->
            reads++
            if (key == "reminder_codes") setOf(10001, 10002) else emptySet()
        }

        val prefs = PreferenceStorage(settings, legacy)
        PreferenceStorage(settings, legacy)

        assertEquals(setOf(10001, 10002), prefs.reminderCodes)
        assertFalse(settings.hasKey("reminder_codes"))
        assertEquals(1, reads)
    }

    @Test fun emptyReminderCodesRemoveTheKey() {
        val prefs = PreferenceStorage(settings)
        prefs.reminderCodes = setOf(10003)

        prefs.reminderCodes = emptySet()

        assertFalse(settings.hasKey("reminder_code_list"))
        assertTrue(prefs.reminderCodes.isEmpty())
    }

    @Test fun singleAddressFrom10Migrates() {
        settings.putString("region", "odeska-oblast")
        settings.putString("group", "2.1")
        settings.putBoolean("notify_changes", false)
        settings.putBoolean("emergency_seen", true)
        settings.putLong("last_reminded", 123L)

        val prefs = PreferenceStorage(settings)

        val migrated = Place(1, "", "odeska-oblast", "2.1", notifyChanges = false)
        assertEquals(listOf(migrated), prefs.places)
        assertTrue(prefs.emergencySeen("odeska-oblast"))
        assertEquals(123L, prefs.lastReminded("odeska-oblast_2.1"))
        assertFalse(settings.hasKey("region"))
    }

    @Test fun seenSignaturesRoundTrip() {
        val prefs = PreferenceStorage(settings)
        val seen = mapOf(LocalDate(2026, 11, 4) to "0101", LocalDate(2026, 11, 5) to "1111")

        prefs.setSeen("kyiv", "1.1", seen)

        assertEquals(seen, prefs.seen("kyiv", "1.1"))
        assertNull(prefs.seen("kyiv", "2.1"))
    }

    @Test fun corruptSeenReadsAsNull() {
        settings.putString("seen_kyiv_1.1", "{broken")

        assertNull(PreferenceStorage(settings).seen("kyiv", "1.1"))
    }

    @Test fun clearingTheLastErrorRemovesTheKey() {
        val prefs = PreferenceStorage(settings)
        prefs.lastError = "HTTP 500"
        assertEquals("HTTP 500", prefs.lastError)

        prefs.lastError = null

        assertNull(prefs.lastError)
        assertFalse(settings.hasKey("last_error"))
    }

    @Test fun recordingAFetchStoresTheEtagAndClearsTheError() {
        val prefs = PreferenceStorage(settings)
        prefs.lastError = "HTTP 500"

        prefs.recordFetch("\"abc\"", nowMs = 1_000L)

        assertEquals("\"abc\"", prefs.etag)
        assertEquals(1_000L, prefs.fetchedAt)
        assertNull(prefs.lastError)
    }

    @Test fun syncListenersFireOnFetchTimeChanges() {
        val prefs = PreferenceStorage(settings)
        var calls = 0
        val listeners = prefs.observeSyncState { calls++ }

        prefs.recordNotModified(nowMs = 5_000L)
        assertTrue(calls > 0)

        val callsBefore = calls
        listeners.forEach { it.deactivate() }
        prefs.recordNotModified(nowMs = 6_000L)

        assertEquals(callsBefore, calls)
    }

    @Test fun deletingTheSelectedPlaceSelectsTheFirstRemaining() {
        val prefs = PreferenceStorage(settings)
        val second = prefs.addPlace(name = "B")
        prefs.selectedPlace = second.id
        prefs.bindWidget(widgetId = 9, placeId = second.id)

        prefs.deletePlace(second.id)

        assertEquals(1, prefs.selectedPlace)
        assertFalse(prefs.isBound(9))
    }

    @Test fun liveIdsMigrateFromTheLegacyKeyOnce() {
        settings.putString("live_ids", "legacy")
        var reads = 0
        val legacy = { key: String ->
            reads++
            if (key == "live_ids") setOf(5001, 5002) else emptySet()
        }

        val prefs = PreferenceStorage(settings, legacy)
        PreferenceStorage(settings, legacy)

        assertEquals(setOf(5001, 5002), prefs.liveNotificationIds)
        assertFalse(settings.hasKey("live_ids"))
        assertEquals(1, reads)
    }

    @Test fun liveCountdownIsOffUntilSwitchedOn() {
        val prefs = PreferenceStorage(settings)
        assertFalse(prefs.liveCountdown)

        prefs.liveCountdown = true

        assertTrue(settings.getBoolean("live_updates", false))
    }

    @Test fun liveDismissalIsStoredPerSchedule() {
        val prefs = PreferenceStorage(settings)

        prefs.setLiveDismissed("odeska-oblast_2.1", startMs = 1_234L)

        assertEquals(1_234L, prefs.liveDismissed("odeska-oblast_2.1"))
        assertEquals(1_234L, settings.getLong("live_dismissed_odeska-oblast_2.1", 0))
        assertEquals(0L, prefs.liveDismissed("kyiv_1.1"))
    }

    @Test fun debugOutageRoundTripsAndClears() {
        val prefs = PreferenceStorage(settings)
        val outage = Interval(
            LocalDateTime(2026, 11, 4, 14, 2),
            LocalDateTime(2026, 11, 4, 14, 7),
        )

        prefs.debugOutage = outage
        val read = PreferenceStorage(settings).debugOutage

        assertEquals(outage.start, read?.start)
        assertEquals(outage.end, read?.end)

        prefs.debugOutage = null

        assertNull(prefs.debugOutage)
        assertFalse(settings.hasKey("debug_outage"))
    }

    @Test fun unreadableDebugOutageIsNull() {
        settings.putString("debug_outage", "soon")

        assertNull(PreferenceStorage(settings).debugOutage)
    }

    @Test fun shortcutsSignatureRoundTrips() {
        val prefs = PreferenceStorage(settings)

        prefs.shortcutsSignature = "a|b"

        assertEquals("a|b", settings.getString("shortcuts_sig", ""))
        assertEquals("a|b", prefs.shortcutsSignature)
    }

    @Test fun unbindingAWidgetForgetsItsLooks() {
        val prefs = PreferenceStorage(settings)
        prefs.bindWidget(widgetId = 4, placeId = 1)
        prefs.widgets.setWidgetLook(widgetId = 4, size = WidgetSizeClass.S22, index = 2)

        prefs.unbindWidget(4)

        assertFalse(prefs.isBound(4))
        assertNull(prefs.widgets.widgetLook(widgetId = 4, size = WidgetSizeClass.S22))
    }

    @Test fun theOldPreviewKeyIsRemoved() {
        settings.putString("preview_key", "9:uk")

        PreferenceStorage(settings)

        assertFalse(settings.hasKey("preview_key"))
    }

    private val settings = MapSettings()
}
