package app.svitlograf.apple

import app.svitlograf.alert.AnnouncedDay
import app.svitlograf.alert.Announcement
import app.svitlograf.alert.PlannedReminder
import app.svitlograf.alert.ReminderPlanner
import app.svitlograf.alert.ScheduleAnnouncer
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.sync.FeedFetcher
import app.svitlograf.sync.UrlSessionFeedFetcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The sync the iOS app, its background task and the widget's refresh button run. */
object AppleSync {
    class Outcome(val succeeded: Boolean, val announcements: List<Announcement>)

    /** Runs on the main thread, so settings listeners fire there. */
    suspend fun run(): Outcome = withContext(Dispatchers.Main) {
        val prefs = AppGroup.prefs
        val result = UrlSessionFeedFetcher(prefs, AppGroup.feedStorage).fetch()
        val announcements = (result as? FeedFetcher.Result.Updated)
            ?.let { ScheduleAnnouncer(prefs).announce(it.feed, ScheduleCalculator.now().date) }
            .orEmpty()

        AppGroup.channelChecker.checkAll()

        Outcome(succeeded = result !is FeedFetcher.Result.Failed, announcements = announcements)
    }

    /** The reminders to schedule now: the soonest [limit] of the outages ahead. */
    fun plannedReminders(limit: Int): List<PlannedReminder> =
        ReminderPlanner.upcoming(
            AppGroup.prefs,
            AppGroup.feedStorage.load(),
            ScheduleCalculator.now(),
            limit,
        )

    /** The days an announcement is about, relative to Kyiv's today. */
    fun days(announcement: Announcement.ScheduleChanged): List<AnnouncedDay> =
        announcement.days(ScheduleCalculator.now().date)
}
