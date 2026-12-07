package app.svitlograf.widget

import android.content.Context
import androidx.annotation.StringRes
import androidx.glance.Visibility
import app.svitlograf.R
import app.svitlograf.model.Interval
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * One line of the upcoming outages list on tall widgets: an outage, or a note about a day without
 * any.
 */
class UpcomingRow(val day: String, val time: String, val duration: String, val outage: Boolean) {
    companion object {
        /**
         * Outages still ahead (or going on), then a line about tomorrow if its schedule isn't
         * known.
         */
        fun listFor(ctx: Context, snapshot: PowerSnapshot, now: LocalDateTime): List<UpcomingRow> {
            val days = listOfNotNull(snapshot.today, snapshot.tomorrow)
            val ahead = ScheduleCalculator.intervals(days).filter { it.end > now }

            val noMoreToday = noMoreTodayRow(ctx, snapshot, ahead, now.date)
            val outages = ahead.map { outageRow(ctx, it, now) }
            return listOfNotNull(noMoreToday) + outages + listOfNotNull(tomorrowRow(ctx, snapshot))
        }

        private fun noMoreTodayRow(
            ctx: Context,
            snapshot: PowerSnapshot,
            ahead: List<Interval>,
            today: LocalDate,
        ): UpcomingRow? {
            val noneToday = ahead.none { it.start.date == today }

            return if (snapshot.today != null && noneToday) {
                note(ctx, R.string.today, R.string.row_no_more)
            } else {
                null
            }
        }

        private fun outageRow(ctx: Context, outage: Interval, now: LocalDateTime): UpcomingRow {
            val day = outage.start.date
            val label = when {
                outage.start <= now -> R.string.now_label
                day == now.date -> R.string.today
                else -> R.string.tomorrow
            }

            val start = ScheduleFormatter.time(outage.start, day)
            val end = ScheduleFormatter.time(outage.end, day)
            val time = "$start–$end"
            val millis = ScheduleCalculator.millisBetween(outage.start, outage.end)
            val duration = WidgetTexts.duration(ctx, millis)
            return UpcomingRow(ctx.getString(label), time, duration, outage = true)
        }

        private fun tomorrowRow(ctx: Context, snapshot: PowerSnapshot): UpcomingRow? {
            val tomorrow = snapshot.tomorrow

            return when {
                tomorrow == null && snapshot.today != null ->
                    note(ctx, R.string.tomorrow, R.string.no_schedule_yet)
                tomorrow != null && ScheduleCalculator.intervals(listOf(tomorrow)).isEmpty() ->
                    note(ctx, R.string.tomorrow, R.string.no_outages)
                else -> null
            }
        }

        private fun note(ctx: Context, @StringRes day: Int, @StringRes text: Int) =
            UpcomingRow(ctx.getString(day), ctx.getString(text), duration = "", outage = false)
    }

    /** Only outages show the dot; notes keep its space, so the columns line up. */
    val dotVisibility: Visibility
        get() = if (outage) Visibility.Visible else Visibility.Invisible
}
