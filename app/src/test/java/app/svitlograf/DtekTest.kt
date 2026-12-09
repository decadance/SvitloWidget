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
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DtekTest {
    private val src = JSONObject(javaClass.getResource("/dtek_odesa.json")!!.readText())
    private val odesa = Dtek.SOURCES.first { it.id == "odeska-oblast" }
    private val day = LocalDate.of(2026, 12, 9)

    private fun wrap(vararg r: JSONObject) = JSONObject().put("regions", JSONArray(r.toList())).toString()

    @Test fun matchesTheMainFeed() {
        // Both scraped the same DTEK page on 09.12.2026 15:16–15:20.
        val ours = Parser.parse(wrap(Dtek.convert(odesa, src, null, day))).region("odeska-oblast")!!
        val feed = Parser.parse(javaClass.getResource("/feed_odesa.json")!!.readText()).region("odeska-oblast")!!
        assertEquals(feed.sortedGroups, ours.sortedGroups)
        for (g in feed.sortedGroups) assertEquals(g, feed.days(g).map { it.date to it.signature }, ours.days(g).map { it.date to it.signature })
        val at = Dtek.convert(odesa, src, null, day).getLong("fetched_at")
        assertEquals(Instant.parse("2026-12-09T13:16:15.562Z").toEpochMilli(), at)
    }

    @Test fun keepsDaysTheSourceDrops() {
        val prev = Dtek.convert(odesa, src, null, day)
        prev.getJSONObject("schedule").getJSONObject("1.1").put("2026-12-10", prev.getJSONObject("schedule").getJSONObject("1.1").getJSONObject("2026-12-09"))
        prev.put("fetched_at", 1000)
        val next = Dtek.convert(odesa, src, prev, day)
        assertTrue(next.getJSONObject("schedule").getJSONObject("1.1").has("2026-12-10"))
        assertEquals(1000, next.getLong("fetched_at"))
        assertFalse(Dtek.convert(odesa, src, prev, day.plusDays(2)).getJSONObject("schedule").getJSONObject("1.1").has("2026-12-10"))
    }

    @Test fun failedScrapeDoesNotMoveTheTime() {
        val bad = JSONObject(src.toString())
        bad.getJSONObject("lastUpdateStatus").put("ok", false).put("at", "2026-12-09T20:00:00Z")
        val prev = JSONObject().put("fetched_at", 1000)
        assertEquals(1000, Dtek.convert(odesa, bad, prev, day).getLong("fetched_at"))
    }

    @Test fun emergencyOnlyForTheRegion() {
        assertTrue(Dtek.emergency("У м. Нікополь та м. Марганець запроваджено екстрені відключення.\nДля решти області стабілізаційні відключення."))
        assertFalse(Dtek.emergency("За наказом НЕК Укренерго 09.12 діють стабілізаційні відключення електроенергії."))
        assertFalse(Dtek.emergency("Аварійні відключення в Іванківській громаді"))
        assertFalse(Dtek.emergency("Екстрені відключення скасовано"))
        assertFalse(Dtek.emergency(""))
    }

    @Test fun backupFillsOnlyWhatTheFeedLacksAndIsNotStale() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sample = javaClass.getResource("/sample.json")!!.readText()
        val noOdesa = JSONObject(sample).let { o ->
            val arr = o.getJSONArray("regions")
            o.put("regions", JSONArray((0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("cpu") != "odeska-oblast" }))
        }.toString()
        File(ctx.filesDir, "feed.json").writeText(noOdesa)
        Held.update(ctx, sample, 1234, noOdesa)
        val prefs = Prefs(ctx)
        prefs.fetchedAt = System.currentTimeMillis()
        assertTrue(prefs.isStale("odeska-oblast"))

        val now = System.currentTimeMillis()
        File(ctx.filesDir, "dtek.json").writeText(wrap(Dtek.convert(odesa, src, null, day).put("fetched_at", now)))
        val feed = Store.load(ctx)!!
        assertEquals(Dtek.load(ctx).single().days("1.1").map { it.signature }, feed.region("odeska-oblast")!!.days("1.1").map { it.signature })
        assertEquals(now, prefs.fetchedAt("odeska-oblast"))
        assertNull(prefs.heldAt("odeska-oblast"))
        assertFalse(prefs.isStale("odeska-oblast"))
        assertNotNull(Held.heldAt(ctx, "odeska-oblast"))

        // The main feed wins.
        File(ctx.filesDir, "feed.json").writeText(sample)
        assertEquals(Parser.parse(sample).region("odeska-oblast")!!.days("1.1").map { it.signature },
            Store.load(ctx)!!.region("odeska-oblast")!!.days("1.1").map { it.signature })
        assertTrue(Dtek.sync(ctx, Parser.parse(sample).let { f -> Feed(f.regions + Dtek.SOURCES.filter { f.region(it.id) == null }.map { RegionData(it.id, it.uk, it.en, false, emptyMap()) }) }))
        assertFalse(File(ctx.filesDir, "dtek.json").exists())
    }
}
