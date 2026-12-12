package app.svitlograf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

/** QA: SvitloBot posts and pages that are odd, broken or from other channel styles. */
class SvitlobotEdgeTest {
    private fun post(text: String, at: String = "2026-12-12T12:00:00Z", id: Int = 1) = Svitlobot.Post(id, Instant.parse(at), text)

    @Test fun apostrophesOfEveryKindMeanPowerBack() {
        for (a in listOf("'", "’", "ʼ", "`", "ʼ")) {
            val e = Svitlobot.event(post("🟢 13:45 Світло з${a}явилося"))
            assertEquals(a, true, e?.on)
            assertEquals(LocalDateTime.of(2026, 12, 12, 13, 45), e?.at)
        }
    }

    @Test fun singleDigitHourAndExtraSpaces() {
        val e = Svitlobot.event(post("🔴 7:05   Світло  зникло\nТривалість: 2 год"))!!
        assertEquals(false, e.on)
        assertEquals(LocalDateTime.of(2026, 12, 12, 7, 5), e.at)
    }

    @Test fun postsThatAreNotEventsAreIgnored() {
        listOf(
            "Розклад відключень на сьогодні, 12.12.2026:\n10:00 - 12:30",
            "Наступне планове: 08:30 - 12:30",
            "Світло буде о 18:00",
            "",
        ).forEach { assertNull(it, Svitlobot.event(post(it))) }
    }

    @Test fun eventFromYesterdayPostedAfterMidnight() {
        // 23:59 reported at 00:05 Kyiv (22:05 UTC).
        val e = Svitlobot.event(post("🟢 23:59 Світло з'явилося", "2026-12-11T22:05:00Z"))!!
        assertEquals(LocalDateTime.of(2026, 12, 11, 23, 59), e.at)
        // A few minutes "ahead" of the post (clock skew) stays on the same day.
        val skew = Svitlobot.event(post("🟢 12:08 Світло з'явилося", "2026-12-12T10:00:00Z"))!!
        assertEquals(LocalDateTime.of(2026, 12, 12, 12, 8), skew.at)
    }

    @Test fun brokenPagesGiveNoPostsInsteadOfCrashing() {
        assertTrue(Svitlobot.parsePosts("").isEmpty())
        assertTrue(Svitlobot.parsePosts("<html><body>Channel is private</body></html>").isEmpty())
        // A post without text (a photo) and one with an unreadable time are skipped; the good one stays.
        val html = """
            <div data-post="x/1"><time datetime="2026-12-12T10:00:00+00:00"></time></div>
            <div data-post="x/2"><div class="tgme_widget_message_text js-message_text">🔴 11:00 Світло зникло</div><time datetime="not a date"></time></div>
            <div data-post="x/3"><div class="tgme_widget_message_text js-message_text">🟢 12:00 Світло з&#39;явилося</div><time datetime="2026-12-12T10:01:00+00:00"></time></div>
        """.trimIndent()
        val posts = Svitlobot.parsePosts(html)
        assertEquals(listOf(3), posts.map { it.id })
        val ch = Svitlobot.parseChannel("x", html)
        assertEquals("x", ch.title)
        assertEquals(true, ch.last?.on)
    }

    @Test fun htmlEntitiesAndTagsInText() {
        assertEquals("a'b\"c <d> & e\nf", Svitlobot.plain("a&#39;b&quot;c &lt;d&gt; &amp; e<br/>f"))
        assertEquals("bold", Svitlobot.plain("<b>bold</b>"))
    }

    @Test fun scheduleUntilMidnightAndOvernight() {
        val days = Svitlobot.schedule("Розклад відключень на сьогодні, 12.12.2026:\n▪️ 22:00 - 24:00\n▪️ 00:00 - 01:30")
        assertEquals(1, days.size)
        assertEquals("00:00–01:30, 22:00–24:00", Logic.formatDay(days[0]))
        // "22:00 - 02:00" runs to the end of the day; the morning part belongs to tomorrow's post.
        val overnight = Svitlobot.schedule("Розклад відключень на сьогодні, 12.12.2026:\n▪️ 22:00 - 02:00")
        assertEquals("22:00–24:00", Logic.formatDay(overnight[0]))
    }

    @Test fun scheduleWithBadDateIsSkipped() {
        assertTrue(Svitlobot.schedule("Розклад відключень на сьогодні, 31.02.2026:\n10:00 - 12:00").isEmpty())
        val ok = Svitlobot.schedule("Розклад відключень на завтра, 13.12.2026:\nВідключень не заплановано")
        assertEquals(LocalDate.of(2026, 12, 13), ok.single().date)
        assertTrue(ok.single().off.none { it })
    }

    @Test fun unreadableStoredStateIsNull() {
        assertNull(Svitlobot.State.fromJson(null))
        assertNull(Svitlobot.State.fromJson("{broken"))
        assertNull(Svitlobot.State.fromJson("{}"))
        val s = Svitlobot.State.fromJson("""{"name":"x","checkedAt":5,"on":null,"since":"bad"}""")
        assertNull(s)
    }

    @Test fun channelNamesOutOfRange() {
        assertNull(Svitlobot.channelName("abc"))
        assertNull(Svitlobot.channelName("a".repeat(33)))
        assertNull(Svitlobot.channelName("1abcd"))
        assertNull(Svitlobot.channelName("https://t.me/s/"))
        assertEquals("abcd", Svitlobot.channelName("abcd"))
    }

    @Test fun factWithoutCheckIsNotTrusted() {
        val st = Svitlobot.State("x", "x", 0, true, null, null, null, emptyList(), null)
        assertNull(Facts.fresh(st, System.currentTimeMillis()))
    }
}
