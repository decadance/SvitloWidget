package app.svitlograf.schedule

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.DaySlots
import app.svitlograf.model.PowerSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.minus

class ScheduleCalculatorTest {
    private companion object {
        const val HOUR_MS = 3_600_000L
    }

    @Test fun millisBetweenCountsTheDstGap() {
        val from = LocalDateTime(2026, 3, 29, 2, 0)
        val to = LocalDateTime(2026, 3, 29, 5, 0)

        assertEquals(2 * HOUR_MS, ScheduleCalculator.millisBetween(from, to))
    }

    @Test fun millisBetweenCountsTheRepeatedHour() {
        val from = LocalDateTime(2026, 10, 25, 2, 0)
        val to = LocalDateTime(2026, 10, 25, 5, 0)

        assertEquals(4 * HOUR_MS, ScheduleCalculator.millisBetween(from, to))
    }

    @Test fun slotAfterTheLastOneStartsTheNextDay() {
        val start = DaySlots.slotStart(LocalDate(2026, 11, 4), DaySlots.SLOTS)

        assertEquals(LocalDateTime(2026, 11, 5, 0, 0), start)
    }

    @Test fun slotIndexAndStartAgree() {
        val start = DaySlots.slotStart(LocalDate(2026, 11, 4), slot = 29)

        assertEquals(LocalDateTime(2026, 11, 4, 14, 30), start)
        assertEquals(29, DaySlots.slotIndex(start))
    }

    @Test fun epochMillisRoundTrips() {
        val kyivTime = LocalDateTime(2026, 11, 4, 13, 22)

        val epochMs = ScheduleCalculator.epochMillis(kyivTime)

        assertEquals(kyivTime, ScheduleCalculator.fromEpochMillis(epochMs))
    }

    @Test fun outageUntilMidnightPrintsAsTwentyFourHundred() {
        val day = LocalDate(2026, 11, 4)
        val off = BooleanArray(DaySlots.SLOTS) { it >= 44 }

        assertEquals("22:00–24:00", ScheduleFormatter.formatDay(DaySlots(day, off)))
    }

    @Test fun dayWithoutOutagesFormatsAsNull() {
        val day = DaySlots(LocalDate(2026, 11, 4), BooleanArray(DaySlots.SLOTS))

        assertNull(ScheduleFormatter.formatDay(day))
    }

    @Test fun dateTimeIsDayMonthAndTime() {
        val moment = LocalDateTime(2025, 11, 1, 14, 26)

        assertEquals("01.11 14:26", ScheduleFormatter.dateTime(moment))
    }

    @Test fun elapsedShareIsHowMuchOfTheRunHasPassed() {
        val days = listOf(day(TODAY, 28..35))

        // The on run began at 00:00 with no yesterday: the 4 h left to 14:00, over 12 h.
        assertEquals(4f / 12f, share(days, hour = 10), 0.001f)
        // The off run 14:00-18:00, a quarter in.
        assertEquals(0.25f, share(days, hour = 15), 0.001f)
        // The on run 18:00-24:00 (tomorrow unknown: no next change).
        assertEquals(0f, share(days, hour = 20), 0.001f)
    }

    @Test fun elapsedShareStretchesARunBackIntoYesterday() {
        val yesterday = day(TODAY.minus(1, DateTimeUnit.DAY), 44..47)
        val days = listOf(yesterday, day(TODAY, 0..3, 28..35))

        // Off from 22:00 yesterday to 02:00: at 00:00 half of the four hours is gone.
        assertEquals(0.5f, share(days, hour = 0), 0.001f)
    }

    @Test fun elapsedShareWithoutYesterdayCountsTheTimeLeftOverTwelveHours() {
        val days = listOf(day(TODAY, 0..3, 28..35))

        // Off until 02:00, seen at 00:30: 1.5 h left of 12 h.
        assertEquals(1.5f / 12f, share(days, hour = 0, minute = 30), 0.001f)
    }

    @Test fun stateStartFallsBackToNullWithoutYesterday() {
        val days = listOf(day(TODAY, 28..35))

        // The on run began at 00:00 and yesterday is unknown.
        assertNull(stateStart(days, hour = 10))
        // The off run 14:00-18:00 is known from today alone.
        assertEquals(TODAY.atTime(14, 0), stateStart(days, hour = 15))
    }

    @Test fun stateStartReachesIntoYesterday() {
        val yesterday = day(TODAY.minus(1, DateTimeUnit.DAY), 44..47)
        val days = listOf(yesterday, day(TODAY, 0..3, 28..35))

        // Off from 22:00 yesterday to 02:00.
        val expected = TODAY.minus(1, DateTimeUnit.DAY).atTime(22, 0)

        assertEquals(expected, stateStart(days, hour = 0))
    }

    private fun stateStart(days: List<DaySlots>, hour: Int): LocalDateTime? {
        val now = TODAY.atTime(hour, 0)
        val snapshot = PowerSnapshot.build(ScheduleFixtures.region(days), GROUP, now)

        return ScheduleCalculator.stateStart(snapshot, days, now)
    }

    private fun share(days: List<DaySlots>, hour: Int, minute: Int = 0): Float {
        val now = TODAY.atTime(hour, minute)
        val snapshot = PowerSnapshot.build(ScheduleFixtures.region(days), GROUP, now)

        return ScheduleCalculator.elapsedShare(snapshot, days, now)
    }
}
