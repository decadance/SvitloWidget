package app.svitlograf.sync

import android.content.Context
import app.svitlograf.alert.Announcement
import app.svitlograf.alert.ScheduleAnnouncer
import app.svitlograf.model.Feed
import app.svitlograf.notification.Notifier
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage

/** Notifies about new or changed schedules and emergency mode after a fresh feed arrives. */
class ChangeAnnouncer(private val ctx: Context, private val feed: Feed) {
    fun announce() {
        ScheduleAnnouncer(PreferenceStorage(ctx))
            .announce(feed, ScheduleCalculator.now().date)
            .forEach(::post)
    }

    private fun post(announcement: Announcement) = when (announcement) {
        is Announcement.ScheduleChanged -> Notifier.scheduleChanged(
            ctx,
            announcement.schedule,
            announcement.region,
            announcement.changes,
            manyPlaces = announcement.manyPlaces,
        )
        is Announcement.Emergency -> Notifier.emergency(ctx, announcement.region, announcement.on)
    }
}
