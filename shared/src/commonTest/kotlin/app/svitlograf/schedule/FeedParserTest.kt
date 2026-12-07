package app.svitlograf.schedule

import app.svitlograf.model.DaySlots
import app.svitlograf.model.Region
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

class FeedParserTest {
    @Test fun slotsAreOnForOneAndOffForOtherNumbers() {
        val day = parseDay(
            """"00:00": 1, "00:30": "1", "01:00": 2, "01:30": "2", "02:00": 1.0, "02:30": 0""",
        )

        assertEquals(
            listOf(false, false, true, true, false, true),
            (0..5).map { day.off[it] },
        )
    }

    @Test fun nullMissingAndObjectSlotsCountAsOn() {
        val day = parseDay(""""00:00": null, "01:00": {"a": 1}, "01:30": "x"""")

        assertFalse(day.off.any { it })
    }

    @Test fun nonObjectGroupIsSkipped() {
        val region = parseRegion(
            """{"cpu": "r", "schedule": {"1.1": [], "2.1": {"2026-11-04": {"00:00": 2}}}}""",
        )

        assertEquals(listOf("2.1"), region.groups.keys.toList())
    }

    @Test fun badDateKeyIsSkipped() {
        val region = parseRegion(
            """{"cpu": "r", "schedule": {"1.1": """ +
                """{"soon": {}, "2026-11-04": {}, "2026-11-05": 1}}}""",
        )

        assertEquals(listOf(LocalDate(2026, 11, 4)), region.days("1.1").map { it.date })
    }

    @Test fun missingScheduleMeansNoGroups() {
        val region = parseRegion("""{"cpu": "r"}""")

        assertTrue(region.groups.isEmpty())
    }

    @Test fun missingNamesFallBackToTheId() {
        val region = parseRegion("""{"cpu": "odeska-oblast", "name_en": "Odesa Region"}""")

        assertEquals("odeska-oblast", region.nameUk)
        assertEquals("Odesa Region", region.nameEn)
    }

    @Test fun emergencyAcceptsBooleansAndTheirStrings() {
        assertTrue(parseRegion("""{"cpu": "r", "emergency": "true"}""").emergency)
        assertTrue(parseRegion("""{"cpu": "r", "emergency": true}""").emergency)
        assertFalse(parseRegion("""{"cpu": "r", "emergency": 5}""").emergency)
        assertFalse(parseRegion("""{"cpu": "r"}""").emergency)
    }

    @Test fun missingRegionsIsRejected() {
        assertFailsWith<IllegalArgumentException> { FeedParser.parse("""{"other": []}""") }
        assertFailsWith<IllegalArgumentException> { FeedParser.parse("""[1]""") }
        assertFailsWith<IllegalArgumentException> { FeedParser.parse("not json") }
    }

    private fun parseRegion(json: String): Region =
        FeedParser.parse("""{"regions": [$json]}""").regions.single()

    private fun parseDay(slots: String): DaySlots =
        parseRegion("""{"cpu": "r", "schedule": {"1.1": {"2026-11-04": {$slots}}}}""")
            .days("1.1")
            .single()
}
