package app.svitlograf.notification

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import androidx.annotation.RequiresApi
import app.svitlograf.AlarmReceiver
import app.svitlograf.MainActivity
import app.svitlograf.R
import app.svitlograf.alert.LivePhase
import app.svitlograf.alert.LivePlanner
import app.svitlograf.localization.localized
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import kotlinx.datetime.LocalDateTime

/**
 * The live countdown notification: an ongoing countdown to an outage, then to the power coming
 * back. On Android 16 it is a progress notification that can be promoted to the status bar.
 */
object LiveNotification {
    /** Builds the notification of [countdown] at [now]; [leadMinutes] is the reminder lead time. */
    fun build(
        context: Context,
        countdown: LivePlanner.Countdown,
        now: LocalDateTime,
        leadMinutes: Int,
        manyPlaces: Boolean,
    ): Notification {
        val ctx = context.localized()
        val phase = countdown.phase
        val outage = phase.outage
        val before = phase is LivePhase.Before
        val day = outage.start.date
        val from = ScheduleFormatter.time(outage.start, day)
        val to = ScheduleFormatter.time(outage.end, day)

        val text = ctx.getString(
            R.string.live_text,
            Notifier.scheduleLabel(ctx, countdown.schedule, manyPlaces),
            from,
            to,
        )
        val title = if (before) {
            ctx.getString(R.string.live_before_title, from)
        } else {
            ctx.getString(R.string.live_during_title, to)
        }
        val dismiss = dismissIntent(ctx, countdown)

        val builder = Notification.Builder(ctx, Notifier.CHANNEL_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ctx.getColor(if (before) R.color.brand else R.color.power_off))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openIntent(ctx, countdown))
            .setDeleteIntent(dismiss)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_EVENT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setWhen(ScheduleCalculator.epochMillis(phase.target))
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .addAction(
                Notification.Action.Builder(null, ctx.getString(R.string.live_hide), dismiss)
                    .build(),
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA) {
            style(ctx, builder, phase, now, leadMinutes)
        } else {
            builder.setStyle(Notification.BigTextStyle().bigText(text))
        }

        return builder.build()
    }

    /**
     * The track: the reminder window (brand), then the outage (red); a bolt moves along it. The
     * request for the status bar chip itself arrived in Android 16 QPR2 (36.1).
     */
    @RequiresApi(Build.VERSION_CODES.BAKLAVA)
    private fun style(
        ctx: Context,
        builder: Notification.Builder,
        phase: LivePhase,
        now: LocalDateTime,
        leadMinutes: Int,
    ) {
        val progress = phase.progress(now, leadMinutes)
        val brand = ctx.getColor(R.color.brand)
        val red = ctx.getColor(R.color.power_off)

        builder.setStyle(
            Notification.ProgressStyle()
                .setProgressSegments(
                    listOf(
                        Notification.ProgressStyle.Segment(progress.leadMinutes).setColor(brand),
                        Notification.ProgressStyle.Segment(progress.outageMinutes).setColor(red),
                    ),
                )
                .setProgressPoints(
                    listOf(Notification.ProgressStyle.Point(progress.leadMinutes).setColor(red)),
                )
                .setProgressTrackerIcon(Icon.createWithResource(ctx, R.drawable.ic_live_tracker))
                .setProgress(progress.elapsedMinutes),
        )

        if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) {
            builder.setRequestPromotedOngoing(true)
        }
    }

    private fun openIntent(ctx: Context, countdown: LivePlanner.Countdown): PendingIntent {
        val placeId = countdown.schedule.firstPlaceId
        val open = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_PLACE, placeId)

        return PendingIntent.getActivity(
            ctx,
            LiveCountdown.ID_LIVE + placeId,
            open,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** Swiping the notification away or tapping Hide hides this outage's countdown. */
    private fun dismissIntent(ctx: Context, countdown: LivePlanner.Countdown): PendingIntent {
        val dismiss = Intent(ctx, AlarmReceiver::class.java)
            .setAction(LiveCountdown.ACTION_DISMISS)
            .putExtra(LiveCountdown.EXTRA_KEY, countdown.schedule.key)
            .putExtra(
                LiveCountdown.EXTRA_START,
                ScheduleCalculator.epochMillis(countdown.phase.outage.start),
            )

        return PendingIntent.getBroadcast(
            ctx,
            LiveCountdown.ID_LIVE + countdown.schedule.firstPlaceId,
            dismiss,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
