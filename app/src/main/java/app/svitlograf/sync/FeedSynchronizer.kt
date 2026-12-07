package app.svitlograf.sync

import android.content.Context
import app.svitlograf.alarm.AlarmScheduler
import app.svitlograf.notification.LiveCountdown
import app.svitlograf.shortcut.AppShortcuts
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetPreviewPublisher
import app.svitlograf.widget.WidgetUpdater
import kotlinx.coroutines.runBlocking

/**
 * Fetches the feed, announces what changed, checks the SvitloBot channels, and refreshes widgets
 * and alarms.
 */
object FeedSynchronizer {
    /** Runs on the sync worker's thread; returns once the widgets are updated too. */
    fun sync(ctx: Context): Boolean {
        val prefs = PreferenceStorage(ctx)
        val feedStorage = FeedStorage(ctx)
        val result = runBlocking { HttpFeedFetcher(prefs, feedStorage).fetch() }

        if (result is FeedFetcher.Result.Updated) ChangeAnnouncer(ctx, result.feed).announce()

        runBlocking {
            ChannelChecker(prefs, feedStorage, HttpChannelFetcher()).checkAll()
            WidgetUpdater.updateAllNow(ctx)
        }
        LiveCountdown.refresh(ctx)
        AppShortcuts.update(ctx)
        WidgetPreviewPublisher.refresh(ctx)
        AlarmScheduler.reschedule(ctx)

        return result !is FeedFetcher.Result.Failed
    }
}
