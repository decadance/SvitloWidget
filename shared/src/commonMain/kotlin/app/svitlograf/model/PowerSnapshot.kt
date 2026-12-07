package app.svitlograf.model

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus

/** Power state of one group at a given moment, with today's and tomorrow's schedule. */
class PowerSnapshot(
    val power: Power,
    /** When the current state ends, if that happens within known data. */
    val nextChange: LocalDateTime?,
    val today: DaySlots?,
    val tomorrow: DaySlots?,
    val emergency: Boolean,
) {
    companion object {
        fun build(region: Region?, group: String?, now: LocalDateTime): PowerSnapshot {
            val days = if (region != null && group != null) region.days(group) else emptyList()
            val today = days.firstOrNull { it.date == now.date }
            val tomorrow = days.firstOrNull { it.date == now.date.plus(1, DateTimeUnit.DAY) }
            val emergency = region?.emergency ?: false

            if (today == null) {
                return PowerSnapshot(
                    power = Power.UNKNOWN,
                    nextChange = null,
                    today = null,
                    tomorrow = tomorrow,
                    emergency = emergency,
                )
            }

            val currentSlot = DaySlots.slotIndex(now)
            val off = today.off[currentSlot]
            val nextChange = nextSwitch(today, tomorrow, currentSlot, off)

            return PowerSnapshot(
                if (off) Power.OFF else Power.ON,
                nextChange,
                today,
                tomorrow,
                emergency,
            )
        }

        /**
         * Start of the first slot after [currentSlot], today and then tomorrow, whose state is
         * not [off].
         */
        private fun nextSwitch(
            today: DaySlots,
            tomorrow: DaySlots?,
            currentSlot: Int,
            off: Boolean,
        ): LocalDateTime? =
            firstSwitch(today, from = currentSlot + 1, off)
                ?: tomorrow?.let { firstSwitch(it, from = 0, off) }

        /** Start of the first slot of [day] from [from] on whose state is not [off]. */
        private fun firstSwitch(day: DaySlots, from: Int, off: Boolean): LocalDateTime? =
            (from until DaySlots.SLOTS)
                .firstOrNull { day.off[it] != off }
                ?.let { DaySlots.slotStart(day.date, it) }
    }
}
