package app.svitlograf

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import java.time.LocalDateTime

/**
 * Ongoing "Live Update" while an outage is near or under way: a countdown to the outage, then to the power coming back.
 * Replaces the plain reminder when enabled. Promoted to the status bar chip on Android 16+.
 */
object Live {
    const val ACTION_DISMISS = "app.svitlograf.LIVE_DISMISS"
    const val EXTRA_KEY = "key"
    const val EXTRA_START = "start"
    private const val ID_LIVE = 5_000

    sealed class Phase(val iv: Interval) {
        class Before(iv: Interval) : Phase(iv)
        class During(iv: Interval) : Phase(iv)
    }

    fun phase(intervals: List<Interval>, now: LocalDateTime, minutesBefore: Int): Phase? {
        intervals.firstOrNull { !now.isBefore(it.start) && now.isBefore(it.end) }?.let { return Phase.During(it) }
        val next = intervals.firstOrNull { it.start.isAfter(now) } ?: return null
        return if (kyivMillisBetween(now, next.start) <= minutesBefore * 60_000L) Phase.Before(next) else null
    }

    fun on(ctx: Context) = Prefs(ctx).liveUpdates

    /** Status bar chip available (Android 16+ and allowed by the user). */
    fun canPromote(ctx: Context): Boolean =
        Build.VERSION.SDK_INT >= 36 && ctx.getSystemService(NotificationManager::class.java).canPostPromotedNotifications()

    private fun ms(t: LocalDateTime) = t.atZone(KYIV).toInstant().toEpochMilli()

    /** Posts, updates or removes the live notification of every followed schedule. */
    fun refresh(context: Context, now: LocalDateTime = LocalDateTime.now(KYIV)) {
        val ctx = context.localized()
        val prefs = Prefs(ctx)
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val places = prefs.places
        val feed = Store.load(ctx)
        val shown = mutableSetOf<Int>()
        val debug = if (BuildConfig.DEBUG) prefs.debugOutage else null
        if (prefs.liveUpdates) for (s in Schedules.followed(places) { it.notifyBefore }) {
            val region = feed?.region(s.region) ?: continue
            if (region.emergency && debug == null) continue
            val ivs = debug?.let { listOf(it) } ?: Logic.intervals(region.days(s.group))
            val p = phase(ivs, now, prefs.minutesBefore) ?: continue
            if (prefs.liveDismissed(s.key) == ms(p.iv.start)) continue
            val id = ID_LIVE + s.places.minOf { it.id }
            if (Notifier.live(ctx, id, build(ctx, s, p, now, prefs.minutesBefore, places.size > 1))) shown += id
        }
        (prefs.liveIds - shown).forEach { nm.cancel(it) }
        prefs.liveIds = shown
    }

    /** Prototype builds: a fake outage from [startIn] to [endIn] minutes from now replaces the real schedule. */
    fun debugOutage(ctx: Context, startIn: Long, endIn: Long) {
        val prefs = Prefs(ctx)
        val now = LocalDateTime.now(KYIV)
        prefs.debugOutage = Interval(now.plusMinutes(startIn).withNano(0), now.plusMinutes(endIn).withNano(0))
        prefs.liveUpdates = true
        refresh(ctx)
        Alarms.reschedule(ctx)
    }

    fun clearDebug(ctx: Context) {
        Prefs(ctx).debugOutage = null
        refresh(ctx)
        Alarms.reschedule(ctx)
    }

    internal fun build(ctx: Context, s: Schedules.Followed, p: Phase, now: LocalDateTime, minutesBefore: Int, multi: Boolean): Notification.Builder {
        val iv = p.iv
        val day = iv.start.toLocalDate()
        val from = Logic.hm(iv.start, day)
        val to = Logic.hm(iv.end, day)
        val before = p is Phase.Before
        val target = if (before) iv.start else iv.end
        // An outage running into a day with no schedule yet has no known end: no countdown to midnight.
        val unknownEnd = iv.open && !before
        // SvitloBot's fact wins over the schedule: say so instead of the scheduled state.
        val fact = s.places.firstNotNullOfOrNull { pl -> pl.channel?.let { Svitlobot.state(ctx, it) } }
        val actual = Facts.resolve(if (before) Power.ON else Power.OFF, fact, System.currentTimeMillis())
        val title = when (actual.deviation) {
            Deviation.ON_UNPLANNED -> ctx.getString(R.string.dev_live_on)
            Deviation.OFF_UNPLANNED -> ctx.getString(R.string.dev_live_off)
            Deviation.NONE -> when {
                before -> ctx.getString(R.string.live_before_title, from)
                iv.open -> ctx.getString(R.string.live_during_open)
                else -> ctx.getString(R.string.live_during_title, to)
            }
        }
        val label = Notifier.label(ctx, s, multi)
        val schedText = if (iv.open) ctx.getString(R.string.live_text_open, label, from) else ctx.getString(R.string.live_text, label, from, to)
        val text = when (actual.deviation) {
            Deviation.ON_UNPLANNED -> (if (iv.open) ctx.getString(R.string.dev_on) else ctx.getString(R.string.dev_on_until, to)) + " · " + label
            else -> schedText
        }

        val first = s.places.minOf { it.id }
        val open = PendingIntent.getActivity(
            ctx, ID_LIVE + first,
            Intent(ctx, HomeActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_PLACE, first),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val dismiss = PendingIntent.getBroadcast(
            ctx, ID_LIVE + first,
            Intent(ctx, AlarmReceiver::class.java).setAction(ACTION_DISMISS)
                .putExtra(EXTRA_KEY, s.key).putExtra(EXTRA_START, ms(iv.start)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val b = Notification.Builder(ctx, Notifier.CH_LIVE)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ctx.getColor(when {
                actual.power == Power.ON && !before -> R.color.power_on
                actual.power == Power.OFF -> R.color.power_off
                else -> R.color.brand
            }))
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setDeleteIntent(dismiss)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_EVENT)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setWhen(if (unknownEnd) ms(iv.start) else ms(target))
            .setShowWhen(!unknownEnd)
            .setUsesChronometer(!unknownEnd)
            .setChronometerCountDown(!unknownEnd)
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.live_hide), dismiss).build())

        if (Build.VERSION.SDK_INT >= 36) {
            // Track: the reminder window (brand) then the outage (red); the bolt moves along it.
            val lead = (kyivMillisBetween(iv.start.minusMinutes(minutesBefore.toLong()), iv.start) / 60_000).toInt().coerceAtLeast(1)
            val outage = (kyivMillisBetween(iv.start, iv.end) / 60_000).toInt().coerceAtLeast(1)
            val elapsed = (kyivMillisBetween(iv.start.minusMinutes(minutesBefore.toLong()), now) / 60_000).toInt()
            b.setStyle(
                Notification.ProgressStyle()
                    .setProgressSegments(listOf(
                        Notification.ProgressStyle.Segment(lead).setColor(ctx.getColor(R.color.brand)),
                        Notification.ProgressStyle.Segment(outage).setColor(ctx.getColor(R.color.power_off)),
                    ))
                    .setProgressPoints(listOf(
                        Notification.ProgressStyle.Point(lead).setColor(ctx.getColor(R.color.power_off)),
                    ))
                    .setProgressTrackerIcon(Icon.createWithResource(ctx, R.drawable.ic_live_tracker))
                    .setProgress(elapsed.coerceIn(0, lead + outage))
                    .setProgressIndeterminate(unknownEnd)
            )
            // The status bar chip request itself arrived in Android 16 QPR2 (36.1).
            if (Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.BAKLAVA_1) b.setRequestPromotedOngoing(true)
        } else {
            b.setStyle(Notification.BigTextStyle().bigText(text))
        }
        return b
    }

    fun onDismiss(ctx: Context, intent: Intent) {
        val key = intent.getStringExtra(EXTRA_KEY) ?: return
        Prefs(ctx).setLiveDismissed(key, intent.getLongExtra(EXTRA_START, 0))
    }
}
