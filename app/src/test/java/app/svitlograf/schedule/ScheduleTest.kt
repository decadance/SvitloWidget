package app.svitlograf.schedule

import app.svitlograf.model.DaySlots
import app.svitlograf.model.GroupComparator
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.Region
import app.svitlograf.model.ScheduleChange
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleTest {
    @Test fun parsesAllRegions() {
        assertEquals(
            listOf("odeska-oblast", "lvivska-oblast", "kyiv", "dnipro-dnem", "chernivetska-oblast"),
            feed.regions.map { it.id },
        )
        assertEquals("Одеська область", odesa.nameUk)
        assertEquals("Odesa Region", odesa.nameEn)
    }

    @Test fun group21MatchesPublishedSchedule() {
        val published = odesa.days("2.1").first { it.date == day }

        assertEquals("03:30–10:30, 14:00–18:00", ScheduleFormatter.formatDay(published))
    }

    @Test fun groupsMatchNews() {
        // Groups where grad.ua and odessa.online agree, 4 Nov 2026
        val agreed = mapOf(
            "1.1" to "03:30–07:30, 14:00–21:30",
            "4.1" to "08:00–14:30, 17:30–21:30",
        )

        agreed.forEach { (group, expected) ->
            val published = odesa.days(group).first { it.date == day }
            assertEquals(group, expected, ScheduleFormatter.formatDay(published))
        }
    }

    @Test fun naturalGroupOrder() {
        assertEquals(
            listOf("1.1", "2.1", "9.1", "10.1", "60.1"),
            listOf("10.1", "2.1", "60.1", "1.1", "9.1").sortedWith(GroupComparator),
        )
        assertEquals(
            listOf("1", "2", "10", "12"),
            listOf("12", "10", "2", "1").sortedWith(GroupComparator),
        )
        assertEquals(
            listOf("1.2", "1.2.0", "1.10"),
            listOf("1.10", "1.2.0", "1.2").sortedWith(GroupComparator),
        )
        assertEquals("1.1", feed.region("kyiv")!!.sortedGroups.first())
    }

    @Test fun snapshotBeforeAfternoonOutage() {
        val snapshot = PowerSnapshot.build(
            odesa,
            group = "2.1",
            now = LocalDateTime(2026, 11, 4, 13, 58),
        )

        assertEquals(Power.ON, snapshot.power)
        assertEquals(LocalDateTime(2026, 11, 4, 14, 0), snapshot.nextChange)
    }

    @Test fun snapshotDuringOutage() {
        val snapshot = PowerSnapshot.build(
            odesa,
            group = "2.1",
            now = LocalDateTime(2026, 11, 4, 15, 10),
        )

        assertEquals(Power.OFF, snapshot.power)
        assertEquals(LocalDateTime(2026, 11, 4, 18, 0), snapshot.nextChange)
    }

    @Test fun eveningWithoutTomorrow() {
        val snapshot = PowerSnapshot.build(
            odesa,
            group = "2.1",
            now = LocalDateTime(2026, 11, 4, 19, 0),
        )

        assertEquals(Power.ON, snapshot.power)
        assertNull(snapshot.nextChange)
    }

    @Test fun unknownCases() {
        val noScheduleThatDay = PowerSnapshot.build(
            odesa,
            group = "2.1",
            now = LocalDateTime(2026, 12, 1, 12, 0),
        )
        val noGroup = PowerSnapshot.build(
            odesa,
            group = null,
            now = LocalDateTime(2026, 11, 4, 12, 0),
        )
        val regionWithoutSchedule = PowerSnapshot.build(
            feed.region("dnipro-dnem"),
            group = "1.1",
            now = LocalDateTime(2026, 11, 4, 12, 0),
        )

        assertEquals(Power.UNKNOWN, noScheduleThatDay.power)
        assertEquals(Power.UNKNOWN, noGroup.power)
        assertEquals(Power.UNKNOWN, regionWithoutSchedule.power)
    }

    @Test fun intervalsMergeAcrossMidnight() {
        val todaySlots = offDuring(42 until 48)
        val tomorrowSlots = offDuring(0 until 8)

        val intervals = ScheduleCalculator.intervals(
            listOf(DaySlots(day, todaySlots), DaySlots(tomorrow, tomorrowSlots)),
        )

        assertEquals(1, intervals.size)
        assertEquals(LocalDateTime(2026, 11, 4, 21, 0), intervals[0].start)
        assertEquals(LocalDateTime(2026, 11, 5, 4, 0), intervals[0].end)
        assertEquals("21:00–24:00", ScheduleFormatter.formatDay(DaySlots(day, todaySlots)))
    }

    @Test fun nextChangeCrossesIntoTomorrow() {
        val todaySlots = offDuring(42 until 48)
        val tomorrowSlots = offDuring(0 until 8)
        val region = testRegion(
            "5.1" to listOf(DaySlots(day, todaySlots), DaySlots(tomorrow, tomorrowSlots)),
        )

        val snapshot = PowerSnapshot.build(
            region,
            group = "5.1",
            now = LocalDateTime(2026, 11, 4, 22, 0),
        )

        assertEquals(Power.OFF, snapshot.power)
        assertEquals(LocalDateTime(2026, 11, 5, 4, 0), snapshot.nextChange)
    }

    @Test fun noOutagesFormatsAsNull() {
        assertNull(ScheduleFormatter.formatDay(DaySlots(day, BooleanArray(DaySlots.SLOTS))))
    }

    @Test fun diffDetectsNewAndChangedDays() {
        val seen = odesa.days("2.1").associate { it.date to it.signature }

        val unchanged = ScheduleChangeDetector.changes(seen, odesa, group = "2.1", today = day)

        assertTrue(unchanged.isEmpty())

        val region = testRegion(
            "2.1" to listOf(
                DaySlots(day, BooleanArray(DaySlots.SLOTS).also { it[30] = true }),
                DaySlots(tomorrow, BooleanArray(DaySlots.SLOTS).also { it[10] = true }),
            ),
        )

        assertEquals(
            listOf(ScheduleChange.DayChanged(day), ScheduleChange.NewDay(tomorrow)),
            ScheduleChangeDetector.changes(seen, region, group = "2.1", today = day),
        )
    }

    @Test fun diffIgnoresPastDays() {
        val region = testRegion(
            "2.1" to listOf(DaySlots(day.minus(1, DateTimeUnit.DAY), BooleanArray(DaySlots.SLOTS))),
        )

        val changes = ScheduleChangeDetector.changes(emptyMap(), region, group = "2.1", today = day)

        assertTrue(changes.isEmpty())
    }

    private val feed = FeedParser.parse(javaClass.getResource("/sample.json")!!.readText())
    private val odesa = feed.region("odeska-oblast")!!
    private val day = LocalDate(2026, 11, 4)
    private val tomorrow = day.plus(1, DateTimeUnit.DAY)

    private fun offDuring(slots: IntRange) = BooleanArray(DaySlots.SLOTS) { it in slots }

    private fun testRegion(vararg groups: Pair<String, List<DaySlots>>) = Region(
        id = "x",
        nameUk = "x",
        nameEn = "x",
        emergency = false,
        groups = mapOf(*groups),
    )
}
