package app.svitlograf

import android.Manifest
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.shortcut.AppShortcuts
import app.svitlograf.storage.PreferenceStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk")
class MainActivityTest {
    @Before fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
    }

    @Test fun plainLaunchShowsSettingsAndAsksForNotifications() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle()

        val requested = shadowOf(activity).lastRequestedPermission.requestedPermissions
        assertTrue(requested.contains(Manifest.permission.POST_NOTIFICATIONS))
        assertTrue(texts(activity).contains("Розташування"))
    }

    @Test fun settingsOfferTheLiveCountdownAndTheWidgetLooks() {
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle()

        val shown = texts(activity)
        assertTrue(shown.contains("Живий відлік"))
        assertTrue(shown.contains("Вигляд віджета"))
        assertTrue(shown.contains("1×1"))
        assertTrue(shown.contains("Додати на робочий стіл"))
    }

    @Test fun recreationKeepsLaterSelectionOverLaunchIntent() {
        val prefs = PreferenceStorage(ctx)
        val firstId = prefs.places.first().id
        val secondId = prefs.addPlace(name = "B").id
        val intent = Intent(ctx, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_PLACE, secondId)

        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()

        assertEquals(secondId, prefs.selectedPlace)

        prefs.selectedPlace = firstId
        controller.recreate()
        settle()

        assertEquals(firstId, prefs.selectedPlace)
    }

    @Test fun sharedTextWithoutChannelLinkIsShownInASnackbar() {
        val controller = launchWithSharedText("привіт")

        assertTrue(texts(controller.get()).contains(BAD_LINK))
    }

    @Test fun recreationDoesNotReapplySharedText() {
        val controller = launchWithSharedText("привіт")

        controller.recreate()
        settle()

        assertFalse(texts(controller.get()).contains(BAD_LINK))
    }

    @Test fun refreshShortcutIsCarriedOutOnce() {
        val controller = launchWith(AppShortcuts.ACTION_REFRESH)

        assertTrue(texts(controller.get()).contains(REFRESHING))

        controller.recreate()
        settle()

        assertFalse(texts(controller.get()).contains(REFRESHING))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun launchWithSharedText(text: String): ActivityController<MainActivity> =
        launchWith(Intent.ACTION_SEND) { it.putExtra(Intent.EXTRA_TEXT, text) }

    private fun launchWith(
        action: String,
        extras: (Intent) -> Intent = { it },
    ): ActivityController<MainActivity> {
        val intent = extras(Intent(ctx, MainActivity::class.java).setAction(action))
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent).setup()

        settle()

        return controller
    }

    private companion object {
        const val BAD_LINK = "Це не схоже на посилання на канал Telegram"
        const val REFRESHING = "Оновлюю…"
    }
}
