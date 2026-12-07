package app.svitlograf.schedule

import app.svitlograf.model.GroupMatch
import app.svitlograf.model.Place
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The channel page parser against a real `t.me/s/<channel>` page and the sample feed. */
class ChannelPageTest {
    @Test fun parsesPostsAndEvents() {
        val page = ChannelParser.parse(CHANNEL, html)

        assertEquals("СвітлоБот ⚡ Desantniy_Bulvar", page.title)
        assertEquals(listOf(57, 59, 77, 107, 109, 116), ChannelParser.posts(html).map { it.id })
        assertEquals(listOf(true, false, false, true), page.events.map { it.on })

        // "&#39;" in post 57 is decoded, so "з'явилося" still matches.
        assertEquals(LocalDateTime(2026, 11, 28, 6, 30), page.events.first().at)

        val last = page.lastEvent
        assertNotNull(last)
        assertTrue(last!!.on)
        assertEquals(LocalDateTime(2026, 12, 4, 15, 1), last.at)
    }

    @Test fun schedulePostOfChannel() {
        val schedule = ChannelParser.parse(CHANNEL, html).schedule

        assertEquals(1, schedule.size)
        assertEquals(LocalDate(2026, 12, 5), schedule.single().date)
        assertEquals("10:00–12:30", ScheduleFormatter.formatDay(schedule.single()))
    }

    @Test fun findsGroupByChannelSchedule() {
        val days = ChannelParser.schedule(
            "Розклад:\nна сьогодні, 04.11.2026:\n▪️03:30 - 10:30\n▪️14:00 - 18:00",
        )

        val matches = GroupMatch.find(feed, days)

        // Odesa 2.1 and 2.2 share this day in the sample.
        assertEquals(
            listOf(GroupMatch("odeska-oblast", "2.1"), GroupMatch("odeska-oblast", "2.2")),
            matches,
        )
        assertNull(GroupMatch.pick(matches, place = null))

        val mine = Place(id = 1, name = "", region = "odeska-oblast", group = "2.2")
        assertEquals("2.2", GroupMatch.pick(matches, mine)?.group)
    }

    @Test fun aDateTheFeedLacksMatchesNothing() {
        val schedule = ChannelParser.parse(CHANNEL, html).schedule

        assertTrue(GroupMatch.find(feed, schedule).isEmpty())
    }

    private val html = javaClass.getResource("/svitlobot_channel.html")!!.readText()
    private val feed = FeedParser.parse(javaClass.getResource("/sample.json")!!.readText())

    private companion object {
        const val CHANNEL = "svitlobot_DesantniyBylv"
    }
}
