package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HeldTest {
    private val sample = javaClass.getResource("/sample.json")!!.readText()

    private fun without(vararg ids: String): String {
        val o = JSONObject(sample)
        val arr = o.getJSONArray("regions")
        val kept = JSONArray()
        for (i in 0 until arr.length()) arr.getJSONObject(i).let { if (it.optString("cpu") !in ids) kept.put(it) }
        return o.put("regions", kept).toString()
    }

    private val day = LocalDate.of(2026, 11, 4)

    /** The sample with [group]'s day [date] removed from [region]. */
    private fun lacking(region: String, group: String, date: String = "2026-11-04", from: String = sample): String {
        val o = JSONObject(from)
        val arr = o.getJSONArray("regions")
        for (i in 0 until arr.length()) arr.getJSONObject(i).takeIf { it.optString("cpu") == region }
            ?.getJSONObject("schedule")?.getJSONObject(group)?.remove(date)
        return o.toString()
    }

    private fun ids(a: JSONArray) = (0 until a.length()).map { a.getJSONObject(it).optString("cpu") }

    @Test fun keepsDroppedRegionsUntilTheyReturn() {
        val dropped = Held.next(JSONObject(sample), 1000, null, JSONObject(without("odeska-oblast")), day)
        assertEquals(listOf("odeska-oblast"), ids(dropped))
        assertEquals(1000, dropped.getJSONObject(0).getLong("held_at"))

        // Still missing on later fetches, however long: keeps the time it was last seen.
        val held = JSONObject().put("regions", dropped)
        val again = Held.next(JSONObject(without("odeska-oblast")), 9_000_000_000, held, JSONObject(without("odeska-oblast")), day)
        assertEquals(listOf("odeska-oblast"), ids(again))
        assertEquals(1000, again.getJSONObject(0).getLong("held_at"))

        assertEquals(0, Held.next(JSONObject(without("odeska-oblast")), 5000, held, JSONObject(sample), day).length())
    }

    private fun current(text: String): String {
        val now = LocalDate.now(KYIV)
        return text.replace("2026-11-05", now.plusDays(1).toString()).replace("2026-11-04", now.toString())
    }

    @Test fun storeShowsHeldRegionWithItsOwnTime() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val feed = File(ctx.filesDir, "feed.json")
        feed.writeText(current(sample))
        Held.update(ctx, sample, 1234, without("odeska-oblast", "kyiv"))
        feed.writeText(current(without("odeska-oblast", "kyiv")))
        val prefs = Prefs(ctx)
        prefs.fetchedAt = 5678

        val loaded = Store.load(ctx)!!
        assertNotNull(loaded.region("odeska-oblast"))
        assertTrue(loaded.region("odeska-oblast")!!.groups.isNotEmpty())
        assertNotNull(loaded.region("kyiv"))
        assertEquals(1234, prefs.fetchedAt("odeska-oblast"))
        assertEquals(5678, prefs.fetchedAt("lvivska-oblast"))
        assertTrue(prefs.isStale("odeska-oblast"))

        Held.update(ctx, without("odeska-oblast", "kyiv"), 5678, sample)
        feed.writeText(current(sample))
        assertFalse(File(ctx.filesDir, "held.json").exists())
        assertNull(Held.heldAt(ctx, "odeska-oblast"))
        assertEquals(5678, prefs.fetchedAt("odeska-oblast"))
        prefs.fetchedAt = System.currentTimeMillis()
        assertFalse(prefs.isStale("odeska-oblast"))
    }

    @Test fun keepsDaysDroppedFromListedRegion() {
        val cut = lacking("kyiv", "1.1")
        val held = Held.next(JSONObject(sample), 1000, null, JSONObject(cut), day)
        assertEquals(listOf("kyiv"), ids(held))
        val e = held.getJSONObject(0)
        assertTrue(e.getBoolean("partial"))
        assertEquals(1000, e.getJSONObject("groups_at").getLong("1.1"))
        assertEquals(setOf("1.1"), e.getJSONObject("schedule").keys().asSequence().toSet())

        val entry = Held.parse(JSONObject().put("regions", held).toString()).getValue("kyiv")
        assertEquals(1000L, entry.at("1.1"))
        assertNull(entry.at("1.2"))
        assertNull(entry.at(null))

        val full = Parser.parse(sample).region("kyiv")!!
        val merged = Held.merge(Parser.parse(cut), listOf(entry))!!.region("kyiv")!!
        assertEquals(full.days("1.1").map { it.signature }, merged.days("1.1").map { it.signature })
        assertEquals(full.days("1.2").map { it.signature }, merged.days("1.2").map { it.signature })
        assertEquals(Parser.parse(cut).regions.size, Held.merge(Parser.parse(cut), listOf(entry))!!.regions.size)

        // Still missing later: keeps the time it was last seen. Back in the feed or in the past: let go.
        val wrapped = JSONObject().put("regions", held)
        val again = Held.next(JSONObject(cut), 9000, wrapped, JSONObject(cut), day)
        assertEquals(1000, again.getJSONObject(0).getJSONObject("groups_at").getLong("1.1"))
        assertEquals(0, Held.next(JSONObject(cut), 9000, wrapped, JSONObject(sample), day).length())
        assertEquals(0, Held.next(JSONObject(sample), 1000, null, JSONObject(cut), day.plusDays(1)).length())
    }

    @Test fun regionDroppedAfterPartialKeepsHeldDays() {
        val cut = lacking("kyiv", "1.1")
        val held = JSONObject().put("regions", Held.next(JSONObject(sample), 1000, null, JSONObject(cut), day))
        val whole = Held.next(JSONObject(cut), 5000, held, JSONObject(without("kyiv")), day)
        assertEquals(listOf("kyiv"), ids(whole))
        val e = whole.getJSONObject(0)
        assertFalse(e.has("partial"))
        assertEquals(5000, e.getLong("held_at"))
        assertTrue(e.getJSONObject("schedule").getJSONObject("1.1").has("2026-11-04"))
    }

    @Test fun staleOnlyForTheGroupThatLostDays() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val cut = lacking("kyiv", "1.1")
        File(ctx.filesDir, "feed.json").writeText(current(cut))
        Held.update(ctx, current(sample), 1234, current(cut), LocalDate.now(KYIV))
        val prefs = Prefs(ctx)
        prefs.fetchedAt = System.currentTimeMillis()
        assertTrue(prefs.isStale("kyiv", "1.1"))
        assertEquals(1234, prefs.fetchedAt("kyiv", "1.1"))
        assertFalse(prefs.isStale("kyiv", "1.2"))
        assertFalse(Held.isWhole(ctx, "kyiv"))
        assertTrue(Store.load(ctx)!!.region("kyiv")!!.days("1.1").any { it.date == LocalDate.now(KYIV) })
    }

    @Test fun feedStillDatedYesterdayIsFrozen() {
        val sample = javaClass.getResource("/sample.json")!!.readText()
        assertEquals(LocalDate.of(2026, 11, 4), Store.feedDay(sample))
        assertTrue(Store.frozen(Store.feedDay(sample), LocalDate.of(2026, 11, 5)))
        assertFalse(Store.frozen(Store.feedDay(sample), LocalDate.of(2026, 11, 4)))
        assertFalse(Store.frozen(Store.feedDay("{\"regions\":[]}")))
    }
}
