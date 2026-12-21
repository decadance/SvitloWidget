package app.svitlograf

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** YASNO's public API answers, as read on 20.12.2026. */
class YasnoTest {
    private fun res(name: String) = javaClass.getResource("/$name")!!.readText()
    private val day = LocalDate.of(2026, 12, 20)
    private val now = Instant.parse("2026-12-20T16:00:00Z").toEpochMilli()
    private val feed = Parser.parse(res("feed_yasno.json"))

    private fun wrap(vararg r: JSONObject) = JSONObject().put("regions", org.json.JSONArray(r.toList())).toString()

    private fun assertMatchesFeed(raw: Yasno.Region, fixture: String) {
        val entry = Yasno.convert(raw, JSONObject(res(fixture)), day, now)
        val ours = Parser.parse(wrap(entry)).region(raw.id)!!
        val theirs = feed.region(raw.id)!!
        assertEquals(theirs.sortedGroups, ours.sortedGroups)
        for (g in theirs.sortedGroups) {
            assertEquals("${raw.id} $g", theirs.days(g).map { it.date to it.signature }, ours.days(g).map { it.date to it.signature })
        }
        assertTrue(entry.getLong("fetched_at") in 1 until now)
        assertFalse(entry.getBoolean("emergency"))
    }

    @Test fun matchesTheMainFeed() {
        assertMatchesFeed(Yasno.Region.KYIV, "yasno_kyiv.json")
        assertMatchesFeed(Yasno.Region.DNIPRO_DNEM, "yasno_dnem.json")
        assertMatchesFeed(Yasno.Region.DNIPRO_CEK, "yasno_cek.json")
    }

    @Test fun rejectsAmbiguousAndMalformedAnswers() {
        for (problem in listOf("Possible", "unknown", "gap", "overlap", "missing", "fraction", "status", "waiting")) {
            val raw = JSONObject(res("yasno_kyiv.json"))
            val d = raw.getJSONObject("1.1").getJSONObject("today")
            val slot = d.getJSONArray("slots").getJSONObject(0)
            when (problem) {
                "gap" -> slot.put("start", 30)
                "overlap" -> slot.put("end", 540)
                "fraction" -> slot.put("end", 510.5)
                "missing" -> d.remove("slots")
                "status" -> d.put("status", "unknown")
                "waiting" -> {
                    d.put("status", "WaitingForSchedule")
                    raw.keys().asSequence().toList().filter { it != "1.1" }.forEach { raw.remove(it) }
                }
                else -> slot.put("type", problem)
            }
            assertTrue(problem, runCatching { Yasno.convert(Yasno.Region.KYIV, raw, day, now) }.isFailure)
        }
    }

    @Test fun emergencyHasNoInventedSlots() {
        val group = JSONObject(res("yasno_kyiv.json")).getJSONObject("1.1")
        group.getJSONObject("today").put("status", "EmergencyShutdowns")
        val entry = Yasno.convert(Yasno.Region.KYIV, JSONObject().put("1.1", group), day, now)
        assertTrue(entry.getBoolean("emergency"))
        assertEquals(0, entry.getJSONObject("schedule").length())
    }
}
