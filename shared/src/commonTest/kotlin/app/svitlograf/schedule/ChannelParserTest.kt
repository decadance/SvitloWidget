package app.svitlograf.schedule

import app.svitlograf.model.ChannelPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

class ChannelParserTest {
    @Test fun eventJustBeforeMidnightBelongsToPreviousDay() {
        // Posted 00:03 Kyiv on 5 Dec about 23:58 on 4 Dec.
        val at = Instant.parse("2026-12-04T22:03:00Z")
        val post = ChannelPage.Post(1, at, "🔴 23:58 Світло зникло")

        val event = ChannelParser.event(post)

        assertNotNull(event)
        assertFalse(event.on)
        assertEquals(LocalDateTime(2026, 12, 4, 23, 58), event.at)
    }

    @Test fun eventStatedAtPostingTimeKeepsItsDay() {
        val at = Instant.parse("2026-12-05T06:31:00Z")
        val post = ChannelPage.Post(2, at, "🟢 08:30 Світло з'явилося")

        val event = ChannelParser.event(post)

        assertNotNull(event)
        assertTrue(event.on)
        assertEquals(LocalDateTime(2026, 12, 5, 8, 30), event.at)
    }

    @Test fun scheduleWithTwoDays() {
        val days = ChannelParser.schedule(
            "Розклад:\n🔖 на сьогодні, 04.11.2026 (Середа):\n▪️03:30 - 10:30 (7 год.)\n" +
                "▪️14:00 - 18:00 (4 год.)\n" +
                "🔖 на завтра, 05.11.2026 (Четвер):\n▪️20:00 - 24:00 (4 год.)",
        )

        assertEquals(listOf(LocalDate(2026, 11, 4), LocalDate(2026, 11, 5)), days.map { it.date })
        assertEquals("03:30–10:30, 14:00–18:00", ScheduleFormatter.formatDay(days[0]))
        assertEquals("20:00–24:00", ScheduleFormatter.formatDay(days[1]))
    }

    @Test fun aDayWithoutRangesHasNoOutages() {
        val days = ChannelParser.schedule("Розклад:\nна сьогодні, 04.11.2026:\nвідключень немає")

        assertEquals(1, days.size)
        assertFalse(days.single().off.any { it })
    }

    @Test fun impossibleDateIsSkipped() {
        val days = ChannelParser.schedule("Розклад:\nна сьогодні, 31.02.2026:\n▪️03:30 - 10:30")

        assertTrue(days.isEmpty())
    }

    @Test fun eventPostIsNotASchedule() {
        val text = "🟢 06:30 Світло з'явилося\nНаступне планове: 08:30 - 12:30"

        assertTrue(ChannelParser.schedule(text).isEmpty())
    }

    @Test fun postsFromMarkup() {
        val posts = ChannelParser.posts(
            """<div data-post="ch/10"><div class="tgme_widget_message_text js" dir="auto">""" +
                """<b>06:30 Світло з&#39;явилося</b><br>Ok</div>""" +
                """<time datetime="2026-11-28T04:30:03+00:00"></time></div>""" +
                """<div data-post="ch/11">""" +
                """<div class="tgme_widget_message_text">no time</div></div>""",
        )

        assertEquals(listOf(10), posts.map { it.id })
        assertEquals("06:30 Світло з'явилося\nOk", posts.single().text)
        assertEquals(Instant.parse("2026-11-28T04:30:03Z"), posts.single().at)
    }

    @Test fun badMarkupGivesNoPosts() {
        val page = ChannelParser.parse("svitlobot_x", "<html>")

        assertTrue(ChannelParser.posts("<html>").isEmpty())
        assertEquals("svitlobot_x", page.title)
        assertTrue(page.events.isEmpty())
        assertTrue(page.schedule.isEmpty())
    }
}
