package app.svitlograf.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDate

class GroupMatchTest {
    @Test fun findsGroupsWithTheSameDaysInGroupOrder() {
        val matches = GroupMatch.find(feed, listOf(day(DAY, 7, 21)))

        assertEquals(listOf(GroupMatch("kyiv", "1.1"), GroupMatch("kyiv", "1.2")), matches)
    }

    @Test fun aDateTheFeedLacksMatchesNothing() {
        val matches = GroupMatch.find(feed, listOf(day(LocalDate(2026, 11, 9), 7, 21)))

        assertEquals(emptyList(), matches)
    }

    @Test fun anEmptyScheduleMatchesNothing() {
        assertEquals(emptyList(), GroupMatch.find(feed, emptyList()))
    }

    @Test fun pickNeedsAPlaceWhenSeveralMatch() {
        val matches = GroupMatch.find(feed, listOf(day(DAY, 7, 21)))
        val place = Place(id = 1, name = "", region = "kyiv", group = "1.2")

        assertNull(GroupMatch.pick(matches, place = null))
        assertEquals(GroupMatch("kyiv", "1.2"), GroupMatch.pick(matches, place))
    }

    @Test fun pickTakesTheOnlyMatch() {
        val matches = GroupMatch.find(feed, listOf(day(DAY, 1, 5)))

        assertEquals(GroupMatch("kyiv", "2.1"), GroupMatch.pick(matches, place = null))
    }

    private val feed = Feed(
        listOf(
            Region(
                id = "kyiv",
                nameUk = "Київ",
                nameEn = "Kyiv",
                emergency = false,
                groups = mapOf(
                    "1.1" to listOf(day(DAY, 7, 21)),
                    "1.2" to listOf(day(DAY, 7, 21)),
                    "2.1" to listOf(day(DAY, 1, 5)),
                ),
            ),
        ),
    )

    private fun day(date: LocalDate, first: Int, end: Int) =
        DaySlots(date, BooleanArray(DaySlots.SLOTS) { slot -> slot in first until end })

    private companion object {
        val DAY = LocalDate(2026, 11, 4)
    }
}
