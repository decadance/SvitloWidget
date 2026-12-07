package app.svitlograf.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.R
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

/** The live countdown notification for Odesa's group 2.1 outage, 14:00–18:00 on 4 Nov. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LiveCountdownTest {
    @Before fun setup() {
        File(ctx.filesDir, "feed.json")
            .writeText(javaClass.getResource("/sample.json")!!.readText())
        shadowOf(ctx.applicationContext as android.app.Application)
            .grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        prefs.updatePlace(prefs.places.first().copy(region = "odeska-oblast", group = "2.1"))
        prefs.liveCountdown = true
    }

    @Test fun anOutageInsideTheLeadTimeGetsACountdown() {
        LiveCountdown.refresh(ctx, BEFORE)

        val notification = posted().single()

        assertEquals(Notifier.CHANNEL_LIVE, notification.channelId)
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
        assertTrue(notification.extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        assertEquals(
            ctx.getString(R.string.live_hide),
            notification.actions.single().title.toString(),
        )
        assertEquals(
            ctx.getString(R.string.live_before_title, "14:00"),
            notification.extras.getString(Notification.EXTRA_TITLE),
        )
        assertEquals(setOf(5_001), prefs.liveNotificationIds)
    }

    @Test fun anOutageUnderwayCountsDownToItsEnd() {
        LiveCountdown.refresh(ctx, DURING)

        val title = posted().single().extras.getString(Notification.EXTRA_TITLE)

        assertEquals(ctx.getString(R.string.live_during_title, "18:00"), title)
    }

    @Test fun hidingItRemovesItUntilTheNextOutage() {
        LiveCountdown.refresh(ctx, DURING)

        LiveCountdown.dismiss(
            ctx,
            Intent()
                .putExtra(LiveCountdown.EXTRA_KEY, "odeska-oblast_2.1")
                .putExtra(LiveCountdown.EXTRA_START, 0L),
        )

        // The hidden start is 0, not this outage's: it stays.
        LiveCountdown.refresh(ctx, DURING)
        assertEquals(1, posted().size)

        val outageStart = app.svitlograf.schedule.ScheduleCalculator
            .epochMillis(LocalDateTime(2026, 11, 4, 14, 0))
        LiveCountdown.dismiss(
            ctx,
            Intent()
                .putExtra(LiveCountdown.EXTRA_KEY, "odeska-oblast_2.1")
                .putExtra(LiveCountdown.EXTRA_START, outageStart),
        )
        LiveCountdown.refresh(ctx, DURING)

        assertTrue(posted().isEmpty())
        assertTrue(prefs.liveNotificationIds.isEmpty())
    }

    @Test fun switchingItOffRemovesEverything() {
        LiveCountdown.refresh(ctx, BEFORE)
        assertEquals(1, posted().size)

        prefs.liveCountdown = false
        LiveCountdown.refresh(ctx, BEFORE)

        assertTrue(posted().isEmpty())
        assertTrue(prefs.liveNotificationIds.isEmpty())
    }

    @Test fun afterTheOutageTheCountdownGoes() {
        LiveCountdown.refresh(ctx, DURING)

        LiveCountdown.refresh(ctx, LocalDateTime(2026, 11, 4, 18, 5))

        assertTrue(posted().isEmpty())
    }

    @Test @Config(sdk = [30]) fun beforeAndroid16ItIsABigTextNotification() {
        LiveCountdown.refresh(ctx, BEFORE)

        val template = posted().single().extras.getString(Notification.EXTRA_TEMPLATE)

        assertEquals(Notification.BigTextStyle::class.java.name, template)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val prefs get() = PreferenceStorage(ctx)

    private fun posted(): List<Notification> = shadowOf(
        ctx.getSystemService(NotificationManager::class.java),
    ).allNotifications.filter { it.channelId == Notifier.CHANNEL_LIVE }

    private companion object {
        val BEFORE = LocalDateTime(2026, 11, 4, 13, 50)
        val DURING = LocalDateTime(2026, 11, 4, 15, 0)
    }
}
