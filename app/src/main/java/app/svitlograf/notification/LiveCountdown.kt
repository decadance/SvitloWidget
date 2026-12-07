package app.svitlograf.notification

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import app.svitlograf.BuildConfig
import app.svitlograf.alert.LivePlanner
import app.svitlograf.localization.localized
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import kotlinx.datetime.LocalDateTime

/**
 * The live countdown: posts, updates and removes the ongoing notification of every followed
 * schedule that has an outage near or under way (see [LivePlanner]). It doesn't replace the plain
 * reminder; both fire.
 */
object LiveCountdown {
    const val ACTION_DISMISS = "app.svitlograf.LIVE_DISMISS"
    const val EXTRA_KEY = "key"
    const val EXTRA_START = "start"

    /** Notification id of a schedule's countdown: this plus its first place's id. */
    const val ID_LIVE = 5_000

    /** Posts, updates or removes the countdown of every followed schedule. */
    fun refresh(context: Context, now: LocalDateTime = ScheduleCalculator.now()) {
        val ctx = context.localized()
        val prefs = PreferenceStorage(ctx)
        val manager = ctx.getSystemService(NotificationManager::class.java)
        val debugOutage = if (BuildConfig.DEBUG) prefs.debugOutage else null
        val manyPlaces = prefs.places.size > 1

        val shown = LivePlanner
            .countdowns(prefs, FeedStorage(ctx).load(), now, debugOutage)
            .mapNotNull { countdown ->
                val id = ID_LIVE + countdown.schedule.firstPlaceId
                val notification =
                    LiveNotification.build(ctx, countdown, now, prefs.minutesBefore, manyPlaces)

                id.takeIf { Notifier.live(ctx, id, notification) }
            }
            .toSet()

        (prefs.liveNotificationIds - shown).forEach(manager::cancel)
        prefs.liveNotificationIds = shown
    }

    /** The user hid the countdown of one outage: it stays hidden until the next one. */
    fun dismiss(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return

        PreferenceStorage(ctx).setLiveDismissed(key, intent.getLongExtra(EXTRA_START, 0))
    }

    /**
     * Whether the status bar chip is allowed (Android 16 and the user's switch); null where
     * there is no such chip.
     */
    fun canPromote(ctx: Context): Boolean? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            ctx.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()
        } else {
            null
        }
}
