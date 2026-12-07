package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.storage.PreferenceStorage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The `reminder_codes` string set of earlier versions becomes a comma-joined string. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PreferenceMigrationTest {
    @Test fun reminderCodesMoveFromTheLegacyStringSet() {
        preferences().edit().putStringSet("reminder_codes", setOf("10001", "10003")).commit()

        val prefs = PreferenceStorage(ctx)

        assertEquals(setOf(10001, 10003), prefs.reminderCodes)
        assertFalse(preferences().contains("reminder_codes"))
        assertTrue(preferences().contains("reminder_code_list"))
    }

    @Test fun migratedCodesSurviveAnotherInstance() {
        preferences().edit().putStringSet("reminder_codes", setOf("10002")).commit()
        PreferenceStorage(ctx)

        val second = PreferenceStorage(ctx)

        assertEquals(setOf(10002), second.reminderCodes)
        assertFalse(preferences().contains("reminder_codes"))
    }

    @Test fun emptyLegacySetLeavesNoCodes() {
        preferences().edit().putStringSet("reminder_codes", emptySet()).commit()

        val prefs = PreferenceStorage(ctx)

        assertEquals(emptySet<Int>(), prefs.reminderCodes)
        assertFalse(preferences().contains("reminder_codes"))
    }

    @Test fun savedCodesRoundTrip() {
        val prefs = PreferenceStorage(ctx)
        prefs.reminderCodes = setOf(10001, 10005)

        assertEquals(setOf(10001, 10005), PreferenceStorage(ctx).reminderCodes)

        prefs.reminderCodes = emptySet()

        assertFalse(preferences().contains("reminder_code_list"))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun preferences() =
        ctx.getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
}
