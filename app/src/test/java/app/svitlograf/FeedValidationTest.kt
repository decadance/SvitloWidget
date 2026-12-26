package app.svitlograf

import org.json.JSONException
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class FeedValidationTest {
    private fun feed(slots: String) =
        """{"regions":[{"cpu":"r","schedule":{"1.1":{"2026-12-19":{$slots}}}}]}"""

    private fun reject(json: String) {
        assertThrows(JSONException::class.java) { Parser.parse(json) }
    }

    @Test fun invalidSlotsNeverBecomePowerOn() {
        for (value in listOf("-1", "99", "3", "\"-1\"", "\"99\"", "2e", "2..5", "2-1", "-", "01", "1.", "1e+", "1e999", "1.5", "false", "null", "{}", "[]", "\"bad\"")) {
            reject(feed(""""00:00":$value"""))
        }
        reject(feed(""""00:00":2,"00:00":1"""))
    }

    @Test fun numbersAndEscapedKeys() {
        val json = feed(""""00:00":1,"00:30":"2","01:00":1e0,"01\u003a30":0,"23:30":2.0""")
        val off = Parser.parse(json).region("r")!!.days("1.1").single().off
        assertEquals(listOf(1, 3, 47), off.indices.filter { off[it] })
    }

    @Test fun malformedUnknownFieldsAndTrailingData() {
        for (raw in listOf("\"\\uZZZZ\"", "\"\\q\"", "\"bad\nline\"", "1e", "[0,]", "00")) {
            reject("""{"extra":$raw,"regions":[]}""")
        }
        val extra = """{"regions":[]} {}"""
        reject(extra)
        assertThrows(JSONException::class.java) { Parser.parseHeld(extra) }
        assertThrows(JSONException::class.java) { Parser.parseBackup(extra) }
    }

    @Test fun deepInputFailsWithoutOverflow() {
        fun nested(n: Int) = """{"regions":[],"extra":""" + "[".repeat(n) + "0" + "]".repeat(n) + "}"
        assertTrue(Parser.parse(nested(8)).regions.isEmpty())
        reject(nested(25000))
    }

    @Test fun realSchedulesMatchReferenceParser() {
        for (file in listOf("sample", "feed_no_tomorrow", "feed_odesa", "feed_poltava", "feed_ternopil")) {
            val raw = javaClass.getResource("/$file.json")!!.readText()
            val json = JSONObject(raw).getJSONArray("regions")
            val feed = Parser.parse(raw)
            assertEquals(json.length(), feed.regions.size)
            for (i in 0 until json.length()) {
                val ref = Parser.parseRegion(json.getJSONObject(i))
                val actual = feed.region(ref.id)!!
                assertEquals(ref.emergency, actual.emergency)
                assertEquals(ref.sortedGroups, actual.sortedGroups)
                for (g in ref.sortedGroups) {
                    assertEquals(ref.days(g).map { it.date to it.signature }, actual.days(g).map { it.date to it.signature })
                }
            }
        }
    }
}
