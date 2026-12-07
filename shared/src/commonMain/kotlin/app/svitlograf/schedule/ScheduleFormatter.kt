package app.svitlograf.schedule

import app.svitlograf.model.DaySlots
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format.char

object ScheduleFormatter {
    /** "14:30"; the midnight that ends [day] is "24:00". */
    fun time(moment: LocalDateTime, day: LocalDate): String {
        val endOfDay = moment.date != day && moment.hour == 0 && moment.minute == 0

        return if (endOfDay) END_OF_DAY else TIME_FORMAT.format(moment.time)
    }

    /** "01.11 14:26": day, month and time, as in "Updated …". */
    fun dateTime(moment: LocalDateTime): String = DATE_TIME_FORMAT.format(moment)

    /**
     * "03:30–10:30, 14:00–18:00"; no outages → null so callers can pick the "no outages" wording.
     */
    fun formatDay(day: DaySlots): String? {
        val outages = ScheduleCalculator.intervals(listOf(day))
        if (outages.isEmpty()) return null

        return outages.joinToString(", ") {
            "${time(it.start, day.date)}–${time(it.end, day.date)}"
        }
    }

    /**
     * A clock has no "24:00", but an outage running until midnight reads better as ending at
     * 24:00 than at 00:00.
     */
    private const val END_OF_DAY = "24:00"

    private val TIME_FORMAT = LocalTime.Format {
        hour()
        char(':')
        minute()
    }

    private val DATE_TIME_FORMAT = LocalDateTime.Format {
        day()
        char('.')
        monthNumber()
        char(' ')
        hour()
        char(':')
        minute()
    }
}
