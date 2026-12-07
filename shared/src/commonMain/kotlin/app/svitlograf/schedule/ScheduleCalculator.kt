package app.svitlograf.schedule

import app.svitlograf.model.DaySlots
import app.svitlograf.model.Interval
import app.svitlograf.model.PowerSnapshot
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** Schedule math. All of it runs on Kyiv wall-clock time. */
object ScheduleCalculator {
    val KYIV: TimeZone = TimeZone.of("Europe/Kiev")

    private const val HALF_DAY_MS = 12 * 3_600_000f

    fun now(): LocalDateTime = Clock.System.now().toLocalDateTime(KYIV)

    /** Epoch milliseconds of a Kyiv wall-clock moment. */
    fun epochMillis(kyivTime: LocalDateTime): Long = kyivTime.toInstant(KYIV).toEpochMilliseconds()

    fun fromEpochMillis(epochMs: Long): LocalDateTime =
        Instant.fromEpochMilliseconds(epochMs).toLocalDateTime(KYIV)

    /** Real time between two Kyiv wall-clock moments, correct across the DST switch. */
    fun millisBetween(from: LocalDateTime, to: LocalDateTime): Long =
        (to.toInstant(KYIV) - from.toInstant(KYIV)).inWholeMilliseconds

    /**
     * The share of the current on/off run that has passed at [now], 0..1: the run is stretched
     * back across midnight into yesterday's slots from [days]. Without yesterday, the time left
     * to the switch over 12 hours (a full share at 12 hours or more).
     */
    fun elapsedShare(snapshot: PowerSnapshot, days: List<DaySlots>, now: LocalDateTime): Float {
        if (snapshot.today == null) return 0f

        val next = snapshot.nextChange ?: return 0f
        val start = stateStart(snapshot, days, now)
            ?: return (millisBetween(now, next) / HALF_DAY_MS).coerceIn(0f, 1f)
        val total = millisBetween(start, next).toFloat()

        return if (total <= 0) 0f else (millisBetween(start, now) / total).coerceIn(0f, 1f)
    }

    /**
     * When the current on/off run began, reaching back across midnight into yesterday's slots from
     * [days]; null without today's schedule, or when the run starts at midnight and yesterday
     * isn't known.
     */
    fun stateStart(
        snapshot: PowerSnapshot,
        days: List<DaySlots>,
        now: LocalDateTime,
    ): LocalDateTime? {
        val today = snapshot.today ?: return null

        val slot = DaySlots.slotIndex(now)
        val off = today.off[slot]
        val firstSlot = (slot downTo 1).firstOrNull { today.off[it - 1] != off } ?: 0

        if (firstSlot > 0) return DaySlots.slotStart(today.date, firstSlot)

        val yesterday = days.firstOrNull { it.date == today.date.minus(1, DateTimeUnit.DAY) }
            ?: return null
        val firstSlotYesterday =
            (yesterday.off.size downTo 1).firstOrNull { yesterday.off[it - 1] != off } ?: 0

        return DaySlots.slotStart(yesterday.date, firstSlotYesterday)
    }

    /** Outage intervals, merged across midnight when consecutive days touch. */
    fun intervals(days: List<DaySlots>): List<Interval> {
        val outages = mutableListOf<Interval>()
        var previousDay: DaySlots? = null

        for (day in days) {
            val followsPreviousDay =
                previousDay != null && day.date == previousDay.date.plus(1, DateTimeUnit.DAY)

            for (outage in dayOutages(day)) {
                val last = outages.lastOrNull()
                // An outage from midnight continues yesterday's one that ran until midnight.
                if (last != null && followsPreviousDay && last.end == outage.start) {
                    outages[outages.lastIndex] = Interval(last.start, outage.end)
                } else {
                    outages += outage
                }
            }

            previousDay = day
        }

        return outages
    }

    /** One interval per run of consecutive off slots. */
    private fun dayOutages(day: DaySlots): List<Interval> {
        val outages = mutableListOf<Interval>()
        var slot = 0

        while (slot < DaySlots.SLOTS) {
            if (day.off[slot]) {
                val end = (slot until DaySlots.SLOTS).firstOrNull { !day.off[it] } ?: DaySlots.SLOTS
                outages += Interval(
                    DaySlots.slotStart(day.date, slot),
                    DaySlots.slotStart(day.date, end),
                )
                slot = end
            } else {
                slot++
            }
        }

        return outages
    }
}
