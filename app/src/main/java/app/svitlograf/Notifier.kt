package app.svitlograf

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

fun Context.locale(): Locale = resources.configuration.locales[0]
fun Context.lang(): String = if (locale().language == "uk") "uk" else "en"

object Notifier {
    const val CH_FACT = "power_state"
    const val CH_CHANGES = "changes"
    const val CH_REMIND = "reminders"
    /**
     * Live countdown: default importance so it shows on the lock screen and AOD (silent ones are hidden there),
     * but with no sound or vibration; the reminder on [CH_REMIND] is the one that alerts.
     */
    const val CH_LIVE = "live_countdown"
    private const val CH_UPDATES = "updates"
    private const val ID_CHANGES = 1_000
    private const val ID_REMIND = 2_000
    private const val ID_EMERGENCY = 3_000
    private const val ID_UPDATE = 4_000

    fun clearPlace(ctx: Context, old: Place, places: List<Place>) {
        val manager = ctx.getSystemService(NotificationManager::class.java)
        manager.cancel(7000 + old.id)
        for (s in Schedules.followed(places).filter { it.key == old.scheduleKey }) {
            manager.cancel(ID_CHANGES + s.places.minOf { it.id })
            s.places.filter { it.notifyBefore }.minOfOrNull { it.id }?.let { manager.cancel(ID_REMIND + it) }
        }
    }

    fun createChannels(context: Context) {
        val ctx = context.localized()
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_FACT, ctx.getString(R.string.fact_channel), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(
            NotificationChannel(CH_CHANGES, ctx.getString(R.string.ch_changes), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = ctx.getString(R.string.ch_changes_desc) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_REMIND, ctx.getString(R.string.ch_remind), NotificationManager.IMPORTANCE_HIGH)
                .apply { description = ctx.getString(R.string.ch_remind_desc) }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_LIVE, ctx.getString(R.string.ch_live), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = ctx.getString(R.string.ch_live_desc)
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        // Prototype builds had it on a low-importance channel, which Android hides on the lock screen.
        nm.deleteNotificationChannel("live")
        if (Updates.enabled) nm.createNotificationChannel(
            NotificationChannel(CH_UPDATES, ctx.getString(R.string.ch_updates), NotificationManager.IMPORTANCE_LOW)
        )
    }

    fun canPost(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun enabled(ctx: Context, channel: String) =
        ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(channel)?.importance != NotificationManager.IMPORTANCE_NONE

    fun test(ctx: Context) = post(ctx, CH_REMIND, -1, ctx.getString(R.string.check_test), ctx.getString(R.string.check_body))

    private fun post(context: Context, channel: String, id: Int, title: String, text: String, placeId: Int? = null, emergency: Boolean = false): Boolean {
        val ctx = context.localized()
        val kind = when {
            channel == CH_FACT -> Quiet.FACT
            channel == CH_REMIND -> Quiet.REMIND
            emergency -> Quiet.EMERGENCY
            channel == CH_CHANGES -> Quiet.CHANGES
            else -> null
        }
        if (id != -1 && kind != null && Quiet.read(ctx).blocks(kind)) return false
        if (!canPost(ctx) || !enabled(ctx, channel)) return false
        createChannels(ctx)
        val intent = Intent(ctx, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { placeId?.let { putExtra(MainActivity.EXTRA_PLACE, it) } }
        val open = PendingIntent.getActivity(
            ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ctx.getColor(R.color.brand))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
        return true
    }

    fun dayLabel(context: Context, date: LocalDate, today: LocalDate = LocalDateTime.now(KYIV).toLocalDate()): String {
        val ctx = context.localized()
        val fmt = DateTimeFormatter.ofPattern("d MMMM", ctx.locale())
        return when (date) {
            today -> ctx.getString(R.string.day_today)
            today.plusDays(1) -> ctx.getString(R.string.day_tomorrow, date.format(fmt))
            else -> date.format(fmt)
        }
    }

    fun describe(ctx: Context, day: DaySlots?): String =
        day?.let { Logic.formatDay(it) } ?: ctx.localized().getString(R.string.no_outages)

    /** "Group 2.1", or "Home, Work · group 2.1" when the user follows several addresses. */
    fun label(context: Context, s: Schedules.Followed, multi: Boolean): String = context.localized().let { ctx ->
        if (!multi) ctx.getString(R.string.group_fmt, s.group)
        else s.places.joinToString(", ") { it.displayName(ctx) } + " · " + ctx.getString(R.string.group_lower, s.group)
    }

    fun powerChanged(context: Context, place: Place, state: Svitlobot.State) {
        val ctx = context.localized()
        val on = state.on ?: return
        val at = state.since ?: return
        val title = ctx.getString(if (on) R.string.fact_returned else R.string.fact_lost, place.displayName(ctx))
        val body = buildList {
            add(ctx.getString(R.string.channel_status, at.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))))
            val last = state.history.lastOrNull()
            val previous = state.history.getOrNull(state.history.size - 2)
            if (on && last?.at == at && previous != null && last.closes(previous)) {
                add(ctx.getString(R.string.fact_duration, Widget.duration(ctx, kyivMillisBetween(previous.at, at))))
            }
        }.joinToString(" · ")
        post(ctx, CH_FACT, 7000 + place.id, title, body, place.id)
    }

    fun scheduleChanged(context: Context, s: Schedules.Followed, region: RegionData, changes: List<Change>, multi: Boolean, seen: Map<LocalDate, String>) {
        val ctx = context.localized()
        val days = region.days(s.group).associateBy { it.date }
        val lines = changes.map { c ->
            when (c) {
                is Change.NewDay -> ctx.getString(R.string.notif_day_new, dayLabel(ctx, c.date), describe(ctx, days[c.date]))
                is Change.DayChanged -> {
                    val day = days[c.date]
                    val delta = day?.let { Diff.delta(seen[c.date], it) }
                    if (delta == null) ctx.getString(R.string.notif_day_changed, dayLabel(ctx, c.date), describe(ctx, day))
                    else buildList {
                        delta.removed?.let { add(ctx.getString(R.string.removed_hours, it)) }
                        delta.added?.let { add(ctx.getString(R.string.added_hours, it)) }
                        if (delta.minutes != 0) add(ctx.getString(
                            if (delta.minutes > 0) R.string.more_power else R.string.less_power,
                            Widget.duration(ctx, kotlin.math.abs(delta.minutes) * 60_000L)
                        ))
                    }.joinToString("\n", prefix = dayLabel(ctx, c.date) + " · ")
                }
            }
        }
        val first = s.places.minOf { it.id }
        val title = if (changes.all { it is Change.NewDay }) ctx.getString(R.string.notif_new_title, label(ctx, s, multi))
        else ctx.getString(R.string.notif_changed_title, label(ctx, s, multi))
        post(ctx, CH_CHANGES, ID_CHANGES + first, title, lines.joinToString("\n"), first)
    }

    fun emergency(context: Context, region: RegionData, on: Boolean) {
        val ctx = context.localized()
        val name = region.name(ctx.lang())
        val id = ID_EMERGENCY + Math.floorMod(region.id.hashCode(), 99)
        if (on) post(ctx, CH_CHANGES, id, ctx.getString(R.string.notif_emergency_on), ctx.getString(R.string.notif_emergency_on_body, name), emergency = true)
        else post(ctx, CH_CHANGES, id, ctx.getString(R.string.notif_emergency_off), ctx.getString(R.string.notif_emergency_off_body, name), emergency = true)
    }

    fun reminder(context: Context, s: Schedules.Followed, iv: Interval, minutes: Long, multi: Boolean): Boolean {
        val ctx = context.localized()
        val day = iv.start.toLocalDate()
        val first = s.places.minOf { it.id }
        val title = if (minutes <= 1) ctx.getString(R.string.remind_now) else ctx.getString(R.string.remind_title, minutes)
        val body = if (iv.open) ctx.getString(R.string.remind_body_open, label(ctx, s, multi), Logic.hm(iv.start, day))
            else ctx.getString(R.string.remind_body, label(ctx, s, multi), Logic.hm(iv.start, day), Logic.hm(iv.end, day))
        return post(ctx, CH_REMIND, ID_REMIND + first, title, body, first)
    }

    /** Posts a live (ongoing) notification; false when notifications are off. */
    fun live(context: Context, id: Int, builder: Notification.Builder): Boolean {
        val ctx = context.localized()
        if (Quiet.read(ctx).blocks(Quiet.REMIND) || !canPost(ctx) || !enabled(ctx, CH_LIVE)) return false
        createChannels(ctx)
        ctx.getSystemService(NotificationManager::class.java).notify(id, builder.build())
        return true
    }

    fun updateAvailable(context: Context, versionName: String) = context.localized().let { ctx ->
        post(ctx, CH_UPDATES, ID_UPDATE, ctx.getString(R.string.notif_update_title, versionName), ctx.getString(R.string.notif_update_body))
    }
}
