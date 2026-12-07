package app.svitlograf

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.svitlograf.alarm.AlarmScheduler
import app.svitlograf.notification.LiveCountdown
import app.svitlograf.shortcut.AppShortcuts
import app.svitlograf.sync.SyncScheduler
import app.svitlograf.widget.WidgetUpdater

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            AlarmScheduler.ACTION_REMIND -> AlarmScheduler.onRemind(ctx, intent)
            LiveCountdown.ACTION_DISMISS -> LiveCountdown.dismiss(ctx, intent)
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED -> {
                SyncScheduler.schedulePeriodic(ctx)
                SyncScheduler.now(ctx)
            }
        }

        LiveCountdown.refresh(ctx)
        AppShortcuts.update(ctx)
        AlarmScheduler.reschedule(ctx)
        WidgetUpdater.updateAll(ctx, goAsync())
    }
}
