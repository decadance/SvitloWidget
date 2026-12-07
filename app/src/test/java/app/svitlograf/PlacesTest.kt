package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Place
import app.svitlograf.storage.PreferenceStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlacesTest {
    @Test fun migratesSingleAddressFrom10() {
        preferences()
            .edit()
            .putString("region", "odeska-oblast")
            .putString("group", "2.1")
            .putBoolean("notify_changes", false)
            .putBoolean("notify_before", true)
            .putBoolean("emergency_seen", true)
            .putLong("last_reminded", 123L)
            .putString("seen_odeska-oblast_2.1", "{}")
            .commit()

        val prefs = PreferenceStorage(ctx)

        val migrated = Place(
            id = 1,
            name = "",
            region = "odeska-oblast",
            group = "2.1",
            notifyChanges = false,
            notifyBefore = true,
        )
        assertEquals(listOf(migrated), prefs.places)
        assertTrue(prefs.emergencySeen("odeska-oblast"))
        assertEquals(123L, prefs.lastReminded("odeska-oblast_2.1"))
        assertFalse(preferences().contains("region"))
        // Already announced schedules survive, so updating doesn't re-notify.
        assertTrue(prefs.seen(region = "odeska-oblast", group = "2.1") != null)
        // Unbound widgets placed with 1.0 show the migrated address.
        assertEquals(1, prefs.placeForWidget(42)?.id)
    }

    @Test fun freshInstallHasOneEmptyAddress() {
        val place = PreferenceStorage(ctx).places.single()

        assertFalse(place.configured)
        assertNull(place.scheduleKey)
    }

    @Test fun widgetsBindToAddresses() {
        val prefs = PreferenceStorage(ctx)
        val work = prefs.addPlace("Work")

        prefs.bindWidget(widgetId = 10, placeId = 1)
        prefs.bindWidget(widgetId = 11, placeId = work.id)

        assertEquals(1, prefs.placeForWidget(10)?.id)
        assertEquals(work.id, prefs.placeForWidget(11)?.id)
        assertEquals(listOf(11), prefs.widgetsFor(work.id))

        prefs.deletePlace(work.id)

        assertEquals(1, prefs.placeForWidget(11)?.id)
        assertFalse(prefs.isBound(11))

        prefs.deletePlace(1)

        assertEquals(1, prefs.places.size)
    }

    @Test fun idsAreNeverReused() {
        val prefs = PreferenceStorage(ctx)
        val deleted = prefs.addPlace()

        prefs.deletePlace(deleted.id)

        assertTrue(prefs.addPlace().id > deleted.id)
    }

    @Test fun jsonRoundTrip() {
        val list = listOf(
            Place(id = 1, name = "Дім", region = "odeska-oblast", group = "2.1"),
            Place(
                id = 3,
                name = "",
                region = null,
                group = null,
                notifyChanges = false,
                notifyBefore = false,
            ),
        )

        assertEquals(list, Place.listFromJson(Place.listToJson(list)))
        assertEquals(emptyList<Place>(), Place.listFromJson("not json"))
    }

    @Test fun samePlaceScheduleIsFollowedOnce() {
        val places = listOf(
            Place(id = 1, name = "Home", region = "odeska-oblast", group = "2.1"),
            Place(
                id = 2,
                name = "Mum",
                region = "odeska-oblast",
                group = "2.1",
                notifyBefore = false,
            ),
            Place(id = 3, name = "Work", region = "kyiv", group = "3.1"),
            Place(id = 4, name = "Empty", region = null, group = null),
        )

        val all = FollowedSchedule.from(places)

        assertEquals(listOf("odeska-oblast_2.1", "kyiv_3.1"), all.map { it.key })
        assertEquals(listOf(1, 2), all.first().places.map { it.id })

        val reminders = FollowedSchedule.from(places) { it.notifyBefore }

        assertEquals(listOf(1), reminders.first().places.map { it.id })
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun preferences() =
        ctx.getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
}
