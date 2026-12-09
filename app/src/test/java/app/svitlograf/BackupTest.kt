package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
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
class BackupTest {
    private fun res(name: String) = javaClass.getResource("/$name")!!.readText()
    private val odesaSrc = JSONObject(res("dtek_odesa.json"))
    private fun source(id: String) = Backup.SOURCES.first { it.id == id }
    private val odesa = source("odeska-oblast")
    private val day = LocalDate.of(2026, 12, 9)
    private val now = Instant.parse("2026-12-09T16:00:00Z").toEpochMilli()

    private fun wrap(vararg r: JSONObject) = JSONObject().put("regions", JSONArray(r.toList())).toString()

    private fun assertMatchesFeed(id: String, src: String, feed: String) {
        val ours = Parser.parse(wrap(Backup.convert(source(id), JSONObject(res(src)), null, day, now))).region(id)!!
        val theirs = Parser.parse(res(feed)).region(id)!!
        assertEquals(theirs.sortedGroups, ours.sortedGroups)
        for (g in theirs.sortedGroups) assertEquals("$id $g", theirs.days(g).map { it.date to it.signature }, ours.days(g).map { it.date to it.signature })
    }

    // Each pair was read at the same time as the main feed on 09.12.2026.
    @Test fun dtekMatchesTheMainFeed() = assertMatchesFeed("odeska-oblast", "dtek_odesa.json", "feed_odesa.json")
    @Test fun maybeHalvesMatchTheMainFeed() = assertMatchesFeed("ternopilska-oblast", "oe_ternopil.json", "feed_ternopil.json")
    @Test fun poltavaMaybeHalvesMatchTheMainFeed() = assertMatchesFeed("poltavska-oblast", "oe_poltava.json", "feed_poltava.json")

    @Test fun everyFeedRegionHasABackup() {
        val ids = Backup.SOURCES.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        for (r in Parser.parse(res("sample.json")).regions) if (r.id != "chernivetska-oblast") assertTrue(r.id, r.id in ids)
    }

    @Test fun fetchTime() {
        assertEquals(Instant.parse("2026-12-09T13:16:15.562Z").toEpochMilli(), Backup.convert(odesa, odesaSrc, null, day, now).getLong("fetched_at"))
        // No scrape status: the time of reading, as long as the source has today.
        val tern = JSONObject(res("oe_ternopil.json"))
        assertEquals(now, Backup.convert(source("ternopilska-oblast"), tern, null, day, now).getLong("fetched_at"))
        assertEquals(0, Backup.convert(source("ternopilska-oblast"), tern, null, day.plusDays(1), now).getLong("fetched_at"))
        // A failed scrape does not move it.
        val bad = JSONObject(odesaSrc.toString())
        bad.getJSONObject("lastUpdateStatus").put("ok", false).put("at", "2026-12-09T20:00:00Z")
        assertEquals(1000, Backup.convert(odesa, bad, JSONObject().put("fetched_at", 1000), day, now).getLong("fetched_at"))
    }

    @Test fun keepsDaysTheSourceDrops() {
        val prev = Backup.convert(odesa, odesaSrc, null, day, now)
        val g11 = prev.getJSONObject("schedule").getJSONObject("1.1")
        g11.put("2026-12-10", g11.getJSONObject("2026-12-09"))
        prev.put("fetched_at", 1000)
        val next = Backup.convert(odesa, odesaSrc, prev, day, now)
        assertTrue(next.getJSONObject("schedule").getJSONObject("1.1").has("2026-12-10"))
        assertEquals(1000, next.getLong("fetched_at"))
        assertFalse(Backup.convert(odesa, odesaSrc, prev, day.plusDays(2), now).getJSONObject("schedule").getJSONObject("1.1").has("2026-12-10"))
    }

    @Test fun emergencyOnlyForTheRegion() {
        assertTrue(Backup.emergency("У м. Нікополь та м. Марганець запроваджено екстрені відключення.\nДля решти області стабілізаційні відключення."))
        assertFalse(Backup.emergency("За наказом НЕК Укренерго 09.12 діють стабілізаційні відключення електроенергії."))
        assertFalse(Backup.emergency("Аварійні відключення в Іванківській громаді"))
        assertFalse(Backup.emergency("Екстрені відключення скасовано"))
        assertFalse(Backup.emergency(""))
    }

    @Test fun overrideReplacesTheFeedsCopy() {
        val base = Parser.parse(res("sample.json"))
        val ours = Parser.parse(wrap(Backup.convert(odesa, odesaSrc, null, day, now))).region("odeska-oblast")!!
        assertSame(base, Backup.merge(base, listOf(ours)))
        val merged = Backup.merge(base, listOf(ours), setOf("odeska-oblast"))!!
        assertSame(ours, merged.region("odeska-oblast"))
        assertEquals(base.regions.size, merged.regions.size)
    }

    @Test fun backupFillsOnlyWhatTheFeedLacksAndIsNotStale() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val sample = res("sample.json")
        val noOdesa = JSONObject(sample).let { o ->
            val arr = o.getJSONArray("regions")
            o.put("regions", JSONArray((0 until arr.length()).map { arr.getJSONObject(it) }.filter { it.optString("cpu") != "odeska-oblast" }))
        }.toString()
        File(ctx.filesDir, "feed.json").writeText(noOdesa)
        Held.update(ctx, sample, 1234, noOdesa)
        val prefs = Prefs(ctx)
        prefs.fetchedAt = System.currentTimeMillis()
        assertTrue(prefs.isStale("odeska-oblast"))

        val fresh = System.currentTimeMillis()
        File(ctx.filesDir, "backup.json").writeText(wrap(Backup.convert(odesa, odesaSrc, null, day, now).put("fetched_at", fresh)))
        val feed = Store.load(ctx)!!
        assertEquals(Backup.load(ctx).single().days("1.1").map { it.signature }, feed.region("odeska-oblast")!!.days("1.1").map { it.signature })
        assertEquals(fresh, prefs.fetchedAt("odeska-oblast"))
        assertNull(prefs.heldAt("odeska-oblast"))
        assertFalse(prefs.isStale("odeska-oblast"))
        assertNotNull(Held.heldAt(ctx, "odeska-oblast"))

        // The main feed wins once it has the region and is current.
        File(ctx.filesDir, "feed.json").writeText(sample)
        assertEquals(Parser.parse(sample).region("odeska-oblast")!!.days("1.1").map { it.signature },
            Store.load(ctx)!!.region("odeska-oblast")!!.days("1.1").map { it.signature })
        val all = Parser.parse(sample).let { f -> Feed(f.regions + Backup.SOURCES.filter { f.region(it.id) == null }.map { RegionData(it.id, it.uk, it.en, false, emptyMap()) }) }
        assertTrue(Backup.sync(ctx, all, frozen = false))
        assertFalse(File(ctx.filesDir, "backup.json").exists())
    }
}
