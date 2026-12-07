package app.svitlograf.shortcut

import android.content.Context
import android.content.pm.ShortcutManager
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.storage.PreferenceStorage
import java.io.File
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The app icon's shortcuts: addresses with their state, then Refresh and the map. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class AppShortcutsTest {
    @Before fun setup() {
        File(ctx.filesDir, "feed.json")
            .writeText(javaClass.getResource("/sample.json")!!.readText())

        prefs.updatePlace(
            prefs.places.first().copy(name = "Home", region = "odeska-oblast", group = "2.1"),
        )
        prefs.updatePlace(
            prefs.addPlace("Work").copy(region = "odeska-oblast", group = "2.1"),
        )
        prefs.addPlace("Unset")
    }

    @Test fun addressesComeFirstWithTheirStateThenRefreshAndMap() {
        AppShortcuts.publish(ctx, NOW)

        val shortcuts = manager.dynamicShortcuts

        assertEquals(
            listOf("place_1", "place_2", "refresh", "map"),
            shortcuts.sortedBy { it.rank }.map { it.id },
        )
        assertEquals("Home · on until 14:00", shortcuts.first { it.id == "place_1" }.longLabel)
        assertEquals("Refresh schedules", shortcuts.first { it.id == "refresh" }.longLabel)
        assertEquals("SvitloBot map", shortcuts.first { it.id == "map" }.longLabel)
    }

    @Test fun anUnchangedStateIsNotPublishedAgain() {
        AppShortcuts.publish(ctx, NOW)
        val signature = prefs.shortcutsSignature
        manager.removeAllDynamicShortcuts()

        AppShortcuts.publish(ctx, NOW)

        assertTrue(manager.dynamicShortcuts.isEmpty())
        assertEquals(signature, prefs.shortcutsSignature)
    }

    @Test fun aChangedStateIsPublished() {
        AppShortcuts.publish(ctx, NOW)

        AppShortcuts.publish(ctx, LocalDateTime(2026, 11, 4, 15, 0))

        val label = manager.dynamicShortcuts.first { it.id == "place_1" }.longLabel
        assertEquals("Home · off until 18:00", label)
    }

    @Test fun aLauncherWithFewSlotsKeepsOneAddress() {
        shadowOf(manager).setMaxShortcutCountPerActivity(3)

        AppShortcuts.publish(ctx, NOW)

        assertEquals(
            listOf("place_1", "refresh", "map"),
            manager.dynamicShortcuts.sortedBy { it.rank }.map { it.id },
        )
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceStorage(ctx)
    private val manager get() = ctx.getSystemService(ShortcutManager::class.java)

    private companion object {
        val NOW = LocalDateTime(2026, 11, 4, 13, 10)
    }
}
