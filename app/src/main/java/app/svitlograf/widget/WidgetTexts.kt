package app.svitlograf.widget

import android.content.Context
import androidx.annotation.StringRes
import app.svitlograf.R
import app.svitlograf.localization.displayName
import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import java.util.concurrent.TimeUnit
import kotlinx.datetime.LocalDateTime

/** The widget's words: header, next-switch lines and interval texts, in the app's language. */
class WidgetTexts(
    private val ctx: Context,
    private val data: WidgetData,
    private val snapshot: PowerSnapshot,
) {
    companion object {
        /** "2 h", "30 min" or "2 h 30 min". */
        fun duration(ctx: Context, millis: Long): String {
            val minutes = TimeUnit.MILLISECONDS.toMinutes(millis)
            val hours = TimeUnit.MILLISECONDS.toHours(millis)
            val restMinutes = minutes - TimeUnit.HOURS.toMinutes(hours)

            return when {
                restMinutes == 0L -> ctx.getString(R.string.dur_h, hours)
                hours == 0L -> ctx.getString(R.string.dur_m, minutes)
                else -> ctx.getString(R.string.dur_hm, hours, restMinutes)
            }
        }

        private const val STALE_AFTER_MS = 60 * 60_000L
        private const val MISMATCH_MARK = "⚠ "
    }

    /**
     * "Today: 03:30–10:30 · power 13 h", then the same for tomorrow once its schedule is known.
     * A day without outages has no total.
     */
    val intervalLines: List<String> = buildList {
        snapshot.today?.let { add(dayLine(R.string.intervals_today, it)) }
        snapshot.tomorrow?.let { add(dayLine(R.string.intervals_tomorrow, it)) }
    }

    /**
     * The actual state is fresh and says the opposite of the schedule (power on while it says off
     * and the other way round); a schedule that isn't known can't be contradicted.
     */
    val factMismatch: Boolean
        get() = factCurrent &&
            snapshot.power != Power.UNKNOWN &&
            (snapshot.power == Power.ON) != channel?.on

    /** The emergency banner, or null when there's no emergency (or nothing to show it for). */
    val emergencyBanner: String? = if (snapshot.emergency && data.configured) {
        ctx.getString(R.string.emergency_banner)
    } else {
        null
    }

    /**
     * Header: with several addresses the widget says which one it shows; then when the data was
     * fetched, except in the picker's demo.
     */
    fun subtitle(): String {
        val title = title()
        if (data.fetchedAt == 0L || data.demo) return title

        val fetched = ScheduleCalculator.fromEpochMillis(data.fetchedAt)
        val format = if (stale) R.string.updated_stale_fmt else R.string.updated_fmt
        return ctx.getString(format, title, ScheduleFormatter.time(fetched, fetched.date))
    }

    /** What to say when no switch time is known. */
    fun idleText(): String {
        val fresh = data.region != null && !stale
        val text = when {
            !data.configured -> R.string.setup_hint
            snapshot.power == Power.UNKNOWN && fresh -> R.string.not_published
            snapshot.power == Power.UNKNOWN -> R.string.tap_refresh
            snapshot.tomorrow == null && snapshot.power == Power.ON -> R.string.no_more_today
            snapshot.tomorrow == null -> R.string.until_eod
            else -> R.string.no_change
        }

        return ctx.getString(text)
    }

    /**
     * "· actual: on 2 h" from the address's channel, marked "⚠ " when [factMismatch]; "· actual: ?"
     * when the last read is older than an hour or has no power post; null without a channel.
     */
    fun fact(): String? {
        val state = channel ?: return null
        val on = state.on
        val since = state.since

        if (!factCurrent || on == null || since == null) return ctx.getString(R.string.fact_unknown)

        val elapsed = ScheduleCalculator.millisBetween(since, data.now).coerceAtLeast(0)
        val label = if (on) R.string.fact_on else R.string.fact_off
        val text = ctx.getString(label, duration(ctx, elapsed))

        return if (factMismatch) MISMATCH_MARK + text else text
    }

    /** The countdown pill's label: "Back at 14:30 · in ", or "until 14:30 · " when [short]. */
    fun countdownLabel(next: LocalDateTime, short: Boolean): String {
        val tomorrow = isTomorrow(next)
        val label = when {
            short -> if (tomorrow) R.string.next_until_tomorrow else R.string.next_until
            snapshot.power == Power.ON ->
                if (tomorrow) R.string.next_off_tomorrow else R.string.next_off
            else -> if (tomorrow) R.string.next_on_tomorrow else R.string.next_on
        }

        return ctx.getString(label, clockTime(next))
    }

    /** The next switch as a plain line under the status, for widgets without the pill. */
    fun nextChangeLine(next: LocalDateTime): String {
        val tomorrow = isTomorrow(next)
        val line = when {
            snapshot.power == Power.ON ->
                if (tomorrow) R.string.next_off_at_tomorrow else R.string.next_off_at
            else -> if (tomorrow) R.string.next_on_at_tomorrow else R.string.next_on_at
        }

        return ctx.getString(line, clockTime(next))
    }

    /** "24:00" for a switch at the end of today. */
    fun clockTime(next: LocalDateTime): String = ScheduleFormatter.time(next, data.now.date)

    /** A switch at midnight still belongs to today ("at 24:00"); later ones say "tomorrow". */
    fun isTomorrow(next: LocalDateTime): Boolean {
        val otherDay = next.date != data.now.date
        val midnight = next.hour == 0 && next.minute == 0

        return otherDay && !midnight
    }

    private val stale = System.currentTimeMillis() - data.fetchedAt > STALE_AFTER_MS

    /** The address's channel state; none for an address without a schedule. */
    private val channel: ChannelState?
        get() = data.channel.takeIf { data.configured }

    /** The channel's last power post was read within the hour, by the render clock. */
    private val factCurrent: Boolean
        get() = channel?.isCurrent(ScheduleCalculator.epochMillis(data.now)) == true

    private fun title(): String {
        val place = data.place
        val group = place?.group

        return when {
            place != null && data.manyPlaces && group != null ->
                ctx.getString(R.string.place_group_fmt, place.displayName(ctx), group)
            place != null && data.manyPlaces -> place.displayName(ctx)
            group != null -> ctx.getString(R.string.group_fmt, group)
            else -> ctx.getString(R.string.app_name)
        }
    }

    private fun dayLine(@StringRes label: Int, day: DaySlots): String {
        val line = ctx.getString(label, describe(day))

        return if (day.off.any { it }) {
            ctx.getString(R.string.with_power_total, line, powerTotal(day))
        } else {
            line
        }
    }

    /** The hours with power by the schedule, e.g. "13 h 30 min". */
    private fun powerTotal(day: DaySlots): String {
        val slotsWithPower = day.off.count { off -> !off }
        val minutes = slotsWithPower * DaySlots.SLOT_MINUTES.toLong()

        return duration(ctx, TimeUnit.MINUTES.toMillis(minutes))
    }

    /**
     * The day's outages, or "no outages". [ctx] already has the widget's language, so no
     * system language service is asked.
     */
    private fun describe(day: DaySlots): String =
        ScheduleFormatter.formatDay(day) ?: ctx.getString(R.string.no_outages)

}
