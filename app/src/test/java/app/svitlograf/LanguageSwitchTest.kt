package app.svitlograf

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.localization.AppLanguage
import app.svitlograf.localization.LanguageManager
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Below Android 13 the switch must update Compose text in place, without recreating the
 * activity.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [30], qualifiers = "uk-w411dp-h891dp")
class LanguageSwitchTest {
    @After fun resetLocales() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test fun switchingLanguageKeepsActivityAndUpdatesText() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            ApplicationProvider.getApplicationContext(),
        )
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        settle()

        assertTrue(texts(activity).any { it == "Мова" })

        LanguageManager.select(activity, AppLanguage.ENGLISH)
        settle()

        assertSame(activity, controller.get())
        assertFalse(activity.isDestroyed)

        val after = texts(activity)
        assertTrue(after.any { it == "Language" })
        assertFalse(after.any { it == "Мова" })
    }

    @Config(sdk = [30], qualifiers = "en-w411dp-h891dp")
    @Test fun coldStartShowsAppLanguage() {
        WorkManagerTestInitHelper.initializeTestWorkManager(
            ApplicationProvider.getApplicationContext(),
        )
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags("uk"))

        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        settle()

        val shown = texts(activity)
        assertTrue(shown.any { it == "Мова" })
        assertFalse(shown.any { it == "Language" })
    }
}
