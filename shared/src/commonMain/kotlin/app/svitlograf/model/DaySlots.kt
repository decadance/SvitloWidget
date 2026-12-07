package app.svitlograf.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** One day of a group's schedule: off[slot] == true means no power in that half-hour slot. */
class DaySlots(val date: LocalDate, val off: BooleanArray) {
    companion object {
        const val SLOTS = 48
        const val SLOT_MINUTES = 30

        fun slotIndex(time: LocalDateTime): Int =
            (time.hour * MINUTES_PER_HOUR + time.minute) / SLOT_MINUTES

        /** The start of [slot]; the slot after the last one is the next day's midnight. */
        fun slotStart(date: LocalDate, slot: Int): LocalDateTime {
            val minutes = slot * SLOT_MINUTES
            val day = date.plus(minutes / MINUTES_PER_DAY, DateTimeUnit.DAY)

            val minuteOfDay = minutes % MINUTES_PER_DAY

            return day.atTime(LocalTime.fromSecondOfDay(minuteOfDay * SECONDS_PER_MINUTE))
        }

        private const val MINUTES_PER_HOUR = 60
        private const val MINUTES_PER_DAY = 24 * MINUTES_PER_HOUR
        private const val SECONDS_PER_MINUTE = 60
    }

    /** "0101…" over all slots; equal signatures mean an unchanged day. */
    val signature: String by lazy {
        CharArray(off.size) { slot -> if (off[slot]) '1' else '0' }.concatToString()
    }
}
