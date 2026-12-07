package app.svitlograf

import android.app.Activity
import android.app.NotificationManager
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.localization.AppLanguage
import app.svitlograf.localization.LanguageManager
import app.svitlograf.storage.PreferenceStorage
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk")
class WidgetConfigActivityTest {
    companion object {
        private const val WIDGET_ID = 7
    }

    @Before fun setup() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
    }

    @After fun resetLocales() {
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.getEmptyLocaleList())
    }

    @Test fun showsPickerAndCancelsByDefault() {
        val activity = launch(configureIntent(WIDGET_ID)).get()
        shadowOf(Looper.getMainLooper()).idle()

        val shadowActivity = shadowOf(activity)
        assertEquals(Activity.RESULT_CANCELED, shadowActivity.resultCode)
        assertEquals(
            WIDGET_ID,
            shadowActivity.resultIntent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1),
        )
        assertFalse(activity.isFinishing)
        assertNull(shadowActivity.lastRequestedPermission)
        assertTrue(texts(activity).contains("Яку адресу показувати у віджеті?"))
    }

    @Test fun offersTheLookPickerWithDoneWhereLooksAreAvailable() {
        val prefs = PreferenceStorage(ctx)
        prefs.updatePlace(prefs.places.first().copy(region = "odeska-oblast", group = "2.1"))
        val sampleJson = javaClass.getResource("/sample.json")!!.readText()
        File(ctx.filesDir, "feed.json").writeText(sampleJson)

        val activity = launch(configureIntent(WIDGET_ID)).get()
        shadowOf(Looper.getMainLooper()).idle()

        val shown = texts(activity)
        assertTrue(shown.contains("Готово"))
        assertTrue(shown.contains("Вигляд віджета"))
    }

    @Test fun withoutIdFinishes() {
        val activity = launch(configureIntent()).get()

        assertTrue(activity.isFinishing)
    }

    @Test fun runsNoMainAppSideEffects() {
        launch(configureIntent(WIDGET_ID))
        shadowOf(Looper.getMainLooper()).idle()

        val notifications = ctx.getSystemService(NotificationManager::class.java)
        assertTrue(notifications.notificationChannels.isEmpty())

        val workManager = WorkManager.getInstance(ctx)
        assertTrue(workManager.getWorkInfosForUniqueWork("sync").get().isEmpty())
        assertTrue(workManager.getWorkInfosForUniqueWork("sync_now").get().isEmpty())
    }

    @Test
    @Config(sdk = [30])
    fun usesInAppLanguageBelow33() {
        LanguageManager.select(ctx, AppLanguage.ENGLISH)

        val activity = launch(configureIntent(WIDGET_ID)).get()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(texts(activity).contains("Which address should this widget show?"))
        assertFalse(texts(activity).contains("Done"))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private fun configureIntent(widgetId: Int? = null) =
        Intent(ctx, WidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            if (widgetId != null) putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        }

    private fun launch(intent: Intent) =
        Robolectric.buildActivity(WidgetConfigActivity::class.java, intent).setup()
}
