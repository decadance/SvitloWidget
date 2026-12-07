package app.svitlograf.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import app.svitlograf.MainActivity
import app.svitlograf.R
import app.svitlograf.localization.displayName
import app.svitlograf.localization.language
import app.svitlograf.localization.locale
import app.svitlograf.localization.localized
import app.svitlograf.model.DaySlots
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Interval
import app.svitlograf.model.Region
import app.svitlograf.model.ScheduleChange
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import app.svitlograf.update.UpdateManager
import java.time.format.DateTimeFormatter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlinx.datetime.toJavaLocalDate

/** Posts the app's notifications; every text is built in the app's language. */
object Notifier {
    fun createChannels(context: Context) {
        val ctx = context.localized()
        val manager = ctx.getSystemService(NotificationManager::class.java)

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_CHANGES,
                ctx.getString(R.string.ch_changes),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply { description = ctx.getString(R.string.ch_changes_desc) },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_REMINDERS,
                ctx.getString(R.string.ch_remind),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = ctx.getString(R.string.ch_remind_desc) },
        )

        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_LIVE,
                ctx.getString(R.string.ch_live),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = ctx.getString(R.string.ch_live_desc)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        // Early builds had it on a low-importance channel, which Android hides on the lock
        // screen; a channel's importance can't be raised, so it moved to a new id.
        manager.deleteNotificationChannel(OLD_CHANNEL_LIVE)

        if (UpdateManager.enabled) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_UPDATES,
                    ctx.getString(R.string.ch_updates),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    /** "Group 2.1", or "Home, Work · group 2.1" when the user follows several addresses. */
    fun scheduleLabel(context: Context, schedule: FollowedSchedule, manyPlaces: Boolean): String {
        val ctx = context.localized()
        if (!manyPlaces) return ctx.getString(R.string.group_fmt, schedule.group)

        val names = schedule.places.joinToString(", ") { it.displayName(ctx) }
        return names + " · " + ctx.getString(R.string.group_lower, schedule.group)
    }

    fun scheduleChanged(
        context: Context,
        schedule: FollowedSchedule,
        region: Region,
        changes: List<ScheduleChange>,
        manyPlaces: Boolean,
    ) {
        val ctx = context.localized()
        val days = region.days(schedule.group).associateBy { it.date }
        val lines = changes.map { change ->
            val format = when (change) {
                is ScheduleChange.NewDay -> R.string.notif_day_new
                is ScheduleChange.DayChanged -> R.string.notif_day_changed
            }

            ctx.getString(
                format,
                dayLabel(ctx, change.date),
                describe(ctx, days[change.date]),
            )
        }

        val label = scheduleLabel(ctx, schedule, manyPlaces)
        val title = if (changes.all { it is ScheduleChange.NewDay }) {
            ctx.getString(R.string.notif_new_title, label)
        } else {
            ctx.getString(R.string.notif_changed_title, label)
        }

        val placeId = schedule.firstPlaceId
        post(
            ctx,
            Message(
                CHANNEL_CHANGES,
                ID_CHANGES + placeId,
                title,
                lines.joinToString("\n"),
                placeId,
            ),
        )
    }

    fun emergency(context: Context, region: Region, on: Boolean) {
        val ctx = context.localized()
        val name = region.name(ctx.language())
        val (title, body) = if (on) {
            R.string.notif_emergency_on to R.string.notif_emergency_on_body
        } else {
            R.string.notif_emergency_off to R.string.notif_emergency_off_body
        }

        val id = ID_EMERGENCY + region.id.hashCode().mod(EMERGENCY_ID_RANGE)
        post(ctx, Message(CHANNEL_CHANGES, id, ctx.getString(title), ctx.getString(body, name)))
    }

    fun reminder(
        context: Context,
        schedule: FollowedSchedule,
        outage: Interval,
        minutesLeft: Long,
        manyPlaces: Boolean,
    ) {
        val ctx = context.localized()
        val day = outage.start.date
        val title = if (minutesLeft <= 1) {
            ctx.getString(R.string.remind_now)
        } else {
            ctx.getString(R.string.remind_title, minutesLeft)
        }
        val body = ctx.getString(
            R.string.remind_body,
            scheduleLabel(ctx, schedule, manyPlaces),
            ScheduleFormatter.time(outage.start, day),
            ScheduleFormatter.time(outage.end, day),
        )

        val placeId = schedule.firstPlaceId
        post(ctx, Message(CHANNEL_REMINDERS, ID_REMINDER + placeId, title, body, placeId))
    }

    /** Posts an ongoing live countdown; false when notifications are off. */
    fun live(context: Context, id: Int, notification: Notification): Boolean {
        val ctx = context.localized()
        if (!canPost(ctx)) return false

        createChannels(ctx)
        ctx.getSystemService(NotificationManager::class.java).notify(id, notification)

        return true
    }

    fun updateAvailable(context: Context, versionName: String) {
        val ctx = context.localized()
        val title = ctx.getString(R.string.notif_update_title, versionName)

        post(
            ctx,
            Message(CHANNEL_UPDATES, ID_UPDATE, title, ctx.getString(R.string.notif_update_body)),
        )
    }

    /**
     * The live countdown's channel: default importance but no sound or vibration, so it shows on
     * the lock screen without alerting; the reminder's channel is the one that alerts.
     */
    const val CHANNEL_LIVE = "live_countdown"

    private const val OLD_CHANNEL_LIVE = "live"
    private const val CHANNEL_CHANGES = "changes"
    private const val CHANNEL_REMINDERS = "reminders"
    private const val CHANNEL_UPDATES = "updates"
    private const val ID_CHANGES = 1_000
    private const val ID_REMINDER = 2_000
    private const val ID_EMERGENCY = 3_000
    private const val ID_UPDATE = 4_000
    /** Emergency notification ids per region: ID_EMERGENCY + 0..98. */
    private const val EMERGENCY_ID_RANGE = 99

    /** One notification; tapping it opens the app on [placeId], if given. */
    private class Message(
        val channel: String,
        val id: Int,
        val title: String,
        val text: String,
        val placeId: Int? = null,
    )

    private fun canPost(ctx: Context) =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    private fun post(context: Context, message: Message) {
        val ctx = context.localized()
        if (!canPost(ctx)) return

        createChannels(ctx)

        val openIntent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { message.placeId?.let { putExtra(MainActivity.EXTRA_PLACE, it) } }
        val openOnTap = PendingIntent.getActivity(
            ctx,
            message.id,
            openIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val notification = Notification.Builder(ctx, message.channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ctx.getColor(R.color.brand))
            .setContentTitle(message.title)
            .setContentText(message.text)
            .setStyle(Notification.BigTextStyle().bigText(message.text))
            .setContentIntent(openOnTap)
            .setAutoCancel(true)
            .build()

        ctx.getSystemService(NotificationManager::class.java).notify(message.id, notification)
    }

    private fun dayLabel(
        ctx: Context,
        date: LocalDate,
        today: LocalDate = ScheduleCalculator.now().date,
    ): String {
        val format = DateTimeFormatter.ofPattern("d MMMM", ctx.locale())
        val formatted = format.format(date.toJavaLocalDate())

        return when (date) {
            today -> ctx.getString(R.string.day_today)
            today.plus(1, DateTimeUnit.DAY) -> ctx.getString(R.string.day_tomorrow, formatted)
            else -> formatted
        }
    }

    private fun describe(ctx: Context, day: DaySlots?): String =
        day?.let { ScheduleFormatter.formatDay(it) } ?: ctx.getString(R.string.no_outages)
}
