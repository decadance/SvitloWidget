package app.svitlograf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

class SvitlobotTest {
    private val html = javaClass.getResource("/svitlobot_channel.html")!!.readText()
    private val feed = Parser.parse(javaClass.getResource("/sample.json")!!.readText())

    @Test fun channelNameFromLinks() {
        listOf(
            "https://t.me/svitlobot_DesantniyBylv",
            "t.me/s/svitlobot_DesantniyBylv",
            "https://t.me/svitlobot_DesantniyBylv/116",
            "@svitlobot_DesantniyBylv",
            "svitlobot_DesantniyBylv",
            " http://telegram.me/svitlobot_DesantniyBylv?single ",
        ).forEach { assertEquals(it, "svitlobot_DesantniyBylv", Svitlobot.channelName(it)) }
        assertNull(Svitlobot.channelName("https://svitlobot.in.ua/map"))
        assertNull(Svitlobot.channelName("t.me/"))
        assertEquals("svitlobot_x1", Svitlobot.channelInText("Глянь канал https://t.me/svitlobot_x1 біля нас"))
    }

    @Test fun parsesPostsAndEvents() {
        val ch = Svitlobot.parseChannel("svitlobot_DesantniyBylv", html)
        assertEquals("СвітлоБот ⚡ Desantniy_Bulvar", ch.title)
        assertEquals(listOf(57, 59, 77, 107, 109, 116), Svitlobot.parsePosts(html).map { it.id })
        assertEquals(listOf(true, false, false, true), ch.events.map { it.on })
        // "&#39;" in post 57 is decoded, so "з'явилося" still matches.
        assertEquals(LocalDateTime.of(2026, 11, 28, 6, 30), ch.events.first().at)
        val last = ch.last!!
        assertTrue(last.on)
        assertEquals(LocalDateTime.of(2026, 12, 4, 15, 1), last.at)
    }

    @Test fun eventJustBeforeMidnightBelongsToPreviousDay() {
        // Posted 00:03 Kyiv on 5 Dec about 23:58 on 4 Dec.
        val post = Svitlobot.Post(1, Instant.parse("2026-12-04T22:03:00Z"), "🔴 23:58 Світло зникло")
        val e = Svitlobot.event(post)!!
        assertFalse(e.on)
        assertEquals(LocalDateTime.of(2026, 12, 4, 23, 58), e.at)
    }

    @Test fun schedulePostOfChannel() {
        val ch = Svitlobot.parseChannel("svitlobot_DesantniyBylv", html)
        assertEquals(1, ch.schedule.size)
        assertEquals(LocalDate.of(2026, 12, 5), ch.schedule[0].date)
        assertEquals("10:00–12:30", Logic.formatDay(ch.schedule[0]))
        // "Наступне планове: 08:30 - 12:30" in event posts is not a schedule.
        assertTrue(Svitlobot.schedule("🟢 06:30 Світло з'явилося\nНаступне планове: 08:30 - 12:30").isEmpty())
    }

    @Test fun scheduleWithTwoDays() {
        val days = Svitlobot.schedule(
            "Розклад:\n🔖 на сьогодні, 04.11.2026 (Середа):\n▪️03:30 - 10:30 (7 год.)\n▪️14:00 - 18:00 (4 год.)\n" +
                "🔖 на завтра, 05.11.2026 (Четвер):\n▪️20:00 - 24:00 (4 год.)",
        )
        assertEquals(listOf(LocalDate.of(2026, 11, 4), LocalDate.of(2026, 11, 5)), days.map { it.date })
        assertEquals("03:30–10:30, 14:00–18:00", Logic.formatDay(days[0]))
        assertEquals("20:00–24:00", Logic.formatDay(days[1]))
    }

    @Test fun findsGroupByChannelSchedule() {
        val days = Svitlobot.schedule("Розклад:\nна сьогодні, 04.11.2026:\n▪️03:30 - 10:30\n▪️14:00 - 18:00")
        val m = Svitlobot.matches(feed, days)
        // Odesa 2.1 and 2.2 share this day in the sample.
        assertEquals(listOf("odeska-oblast|2.1", "odeska-oblast|2.2"), m.map { "${it.region}|${it.group}" })
        assertNull(Svitlobot.pick(m, null))
        val mine = Place(1, "", "odeska-oblast", "2.2")
        assertEquals("2.2", Svitlobot.pick(m, mine)!!.group)
        // A date the feed doesn't know matches nothing.
        assertTrue(Svitlobot.matches(feed, Svitlobot.parseChannel("svitlobot_DesantniyBylv", html).schedule).isEmpty())
    }

    @Test fun stateRoundTrip() {
        val s = Svitlobot.State(
            "svitlobot_x", "Title", 123L, false, LocalDateTime.of(2026, 12, 5, 9, 30),
            "kyiv", "2.1", listOf("kyiv|2.1", "kyiv|2.2"), null,
        )
        val r = Svitlobot.State.fromJson(s.toJson())!!
        assertEquals("svitlobot_x", r.name)
        assertEquals(false, r.on)
        assertEquals(LocalDateTime.of(2026, 12, 5, 9, 30), r.since)
        assertEquals("2.1", r.group)
        assertEquals(listOf("kyiv|2.1", "kyiv|2.2"), r.candidates)
        assertNull(r.error)
    }

    @Test fun placeKeepsChannel() {
        val p = Place(3, "Дім", "kyiv", "2.1", channel = "svitlobot_x")
        assertEquals("svitlobot_x", Place.fromJson(p.toJson()).channel)
        assertNull(Place.fromJson(Place(4, "", null, null).toJson()).channel)
    }
}
