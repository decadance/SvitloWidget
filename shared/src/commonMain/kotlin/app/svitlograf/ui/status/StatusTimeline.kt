package app.svitlograf.ui.status

import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.schedule.ScheduleCalculator
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/** The moments a widget's look changes, from the input's `now` to the end of the known schedule. */
object StatusTimeline {
    const val MAX_ENTRIES = 48

    /**
     * Now, each on/off switch of today and tomorrow, just after the next two midnights, and the
     * moments the "updated" mark and the channel's fact expire; sorted, distinct and at most
     * [MAX_ENTRIES].
     */
    fun moments(input: StatusInput): List<LocalDateTime> {
        val ahead = switches(input) + midnights(input.now) + expiries(input)

        return (listOf(input.now) + ahead.filter { it > input.now })
            .distinct()
            .sorted()
            .take(MAX_ENTRIES)
    }

    private const val MIDNIGHT_DELAY_SECONDS = 5
    private const val MIDNIGHTS_AHEAD = 2

    /** The start of every half-hour slot whose state differs from the slot before it. */
    private fun switches(input: StatusInput): List<LocalDateTime> {
        val group = input.place?.group ?: return emptyList()
        val today = input.now.date
        val tomorrow = today.plus(1, DateTimeUnit.DAY)
        val days = input.region
            ?.days(group)
            .orEmpty()
            .filter { it.date == today || it.date == tomorrow }
            .sortedBy { it.date }

        return days
            .flatMap { day ->
                (0 until DaySlots.SLOTS).map { slot ->
                    DaySlots.slotStart(day.date, slot) to day.off[slot]
                }
            }
            .zipWithNext()
            .filter { (before, after) -> before.second != after.second }
            .map { (_, after) -> after.first }
    }

    /** Just after each of the next midnights, when "tomorrow" becomes "today". */
    private fun midnights(now: LocalDateTime): List<LocalDateTime> =
        (1..MIDNIGHTS_AHEAD).map { days ->
            now.date.plus(days, DateTimeUnit.DAY).atTime(0, 0, MIDNIGHT_DELAY_SECONDS)
        }

    private fun expiries(input: StatusInput): List<LocalDateTime> {
        val staleAtMs = input.fetchedAtMs.takeIf { it != 0L }?.plus(StatusState.STALE_AFTER_MS)
        val factExpiresAtMs = input.channel
            ?.checkedAt
            ?.takeIf { it != 0L }
            ?.plus(ChannelState.FRESH_MS)

        return listOfNotNull(staleAtMs, factExpiresAtMs).map(ScheduleCalculator::fromEpochMillis)
    }
}
