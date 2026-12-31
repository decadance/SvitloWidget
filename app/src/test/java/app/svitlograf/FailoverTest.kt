package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FailoverTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now(KYIV)
    private val tomorrow = today.plusDays(1)
    private val source = Backup.SOURCES.first { it.id == "kyiv" }
    private val now = System.currentTimeMillis() - 1000
    private fun slots(off: Boolean) = JSONObject().apply {
        for (i in 0 until SLOTS) put(SLOT_HM[i], if (off) 2 else 1)
    }

    private fun region(off: Boolean, day: LocalDate = today) = JSONObject()
        .put("cpu", "kyiv").put("name_ua", "Київ").put("name_en", "Kyiv")
        .put("emergency", false).put("schedule", JSONObject()
            .put("1.1", JSONObject().put(day.toString(), slots(off))))

    private fun feed(r: JSONObject) = JSONObject().put("date_today", today.toString())
        .put("regions", JSONArray().put(r)).toString()

    private fun load(r: JSONObject) = Parser.parse(feed(r)).regions.single()
    private fun follow() {
        val prefs = Prefs(ctx)
        prefs.updatePlace(prefs.places.first().copy(region = "kyiv", group = "1.1"))
        prefs.fetchedAt = now - 60_000
    }

    @Test fun staleAndUndatedCopiesCannotRollBackToday() {
        val main = load(region(true))
        for (at in listOf(0L, now - 1000, now)) {
            val older = region(false).put("source_at", at).put("fetched_at", now)
            assertNull(Backup.select(source, main, main, now, null, older, true, today))
        }
    }

    @Test fun partialBackupPreservesOtherGroupsAndTomorrowAcrossRecovery() {
        val raw = region(false)
        val schedule = raw.getJSONObject("schedule")
        schedule.getJSONObject("1.1").put(tomorrow.toString(), slots(true))
        schedule.put("1.2", JSONObject().put(today.toString(), slots(true)))
        val main = load(raw)
        val newer = region(true).put("source_at", now).put("fetched_at", now)
        val entry = Backup.select(source, main, main, now - 1, null, newer, true, today)!!
        val recovered = Backup.select(source, main, main, now + 1, entry, null, false, today)!!
        val merged = Backup.merge(Feed(listOf(main)), listOf(load(recovered)), setOf("kyiv"))!!.regions.single()
        assertEquals(listOf(today, tomorrow), merged.days("1.1").map { it.date })
        assertTrue(merged.days("1.1").all { it.off.all { v -> v } })
        assertTrue(merged.days("1.2").single().off[0])
        val caughtUp = load(region(true))
        assertNull(Backup.select(source, caughtUp, caughtUp, now + 2, entry, null, false, today))
    }

    @Test fun missingTodayTriggersYasnoAndFailureKeepsItsDay() {
        follow()
        val main = load(region(false, tomorrow))
        val base = Feed(Backup.SOURCES.map {
            if (it.id == "kyiv") main else RegionData(it.id, it.uk, it.en, false, emptyMap())
        })
        val raw = JSONObject(javaClass.getResource("/yasno_kyiv.json")!!.readText())
        for (g in raw.keys()) {
            val group = raw.getJSONObject(g)
            group.put("updatedOn", Instant.ofEpochMilli(now).toString())
            group.getJSONObject("today").put("date", today.toString())
            group.getJSONObject("tomorrow").put("date", tomorrow.toString())
        }
        val calls = mutableListOf<String>()
        val first = Backup.refresh(ctx, base, false) { url, _ -> calls.add(url); raw.toString() }
        assertEquals(listOf(Yasno.Region.KYIV.url) + Net.feedMirrors(), calls)
        assertTrue(first.changed)
        assertTrue(first.covered)
        val failed = Backup.refresh(ctx, base, true) { _, _ -> error("offline") }
        assertFalse(failed.covered)
        assertTrue(Backup.fetchedAt(ctx, "kyiv", "1.1")!! >= now)
        val merged = Backup.merge(base, Backup.load(ctx), Backup.overrides(ctx))!!
        assertEquals(listOf(today, tomorrow), merged.region("kyiv")!!.days("1.1").map { it.date })
    }

    @Test fun waitingAndFailedScrapesFallThroughToMirrorsWithoutDtek() {
        follow()
        val calls = mutableListOf<String>()
        val base = Feed(listOf(load(region(false, tomorrow))))
        val result = Backup.refresh(ctx, base, true) { url, _ ->
            calls.add(url)
            when {
                "yasno.ua" in url -> """{"1.1":{"updatedOn":"2026-01-01T00:00:00Z","today":{"date":"$today","status":"WaitingForSchedule"}}}"""
                "last-message.json" in url -> feed(region(true))
                else -> """{"lastUpdateStatus":{"ok":false}}"""
            }
        }
        assertTrue(result.changed)
        assertFalse(result.covered)
        assertEquals(listOf(Yasno.Region.KYIV.url, source.url, "https://gpv-ua.com/kyiv", Net.mirrors(source.url).last()) + Net.mirrors(SOURCE_URL)[1], calls)
        assertTrue(Prefs(ctx).isStale("kyiv", "1.1"))
        assertTrue(Backup.load(ctx).single().days("1.1").single().off[0])
    }

    private fun page() = """
        <script data-page="app" type="application/json">{"component":"Region","props":{
        "region":{"slug":"kyiv","health":{"status":"ok","stale":false,"succeededAt":"${Instant.ofEpochMilli(now)}"}},
        "groups":[{"group":"1.1","days":[
        {"date":"$today","status":"scheduled","intervals":[[240,480,"off"],[660,900,"off"],[1290,1440,"off"]],"minutesOff":630},
        {"date":"$tomorrow","status":"unknown","intervals":[],"minutesOff":0}]}]}}</script>
    """.trimIndent()

    @Test fun gpvConfirmsTodayAfterFailedScrape() {
        follow()
        val base = Feed(listOf(load(region(false, tomorrow))))
        val result = Backup.refresh(ctx, base, true) { url, _ ->
            if (url == "https://gpv-ua.com/kyiv") page() else error("offline")
        }
        assertTrue(result.covered)
        assertEquals(now, Backup.fetchedAt(ctx, "kyiv", "1.1"))
        val day = Backup.load(ctx).single().days("1.1").single()
        assertEquals(today, day.date)
        assertEquals((8..15) + (22..29) + (43..47), day.off.indices.filter { day.off[it] })
    }

    @Test fun gpvRejectsStaleOrMalformedData() {
        fun parse(body: String) = Gpv.convert(source, body, today, now)
        for (bad in listOf(
            page().replace("kyiv", "odesa"), page().replace("false", "true"),
            page().replace("240", "241"), page().replace("630", "600"),
            page().replace("off", "maybe"), page().replace("ok", "error"),
            page().replace(Instant.ofEpochMilli(now).toString(), Instant.ofEpochMilli(now - STALE_MS - 1).toString()),
        )) assertTrue(runCatching { parse(bad) }.isFailure)
        val empty = page().replace("[240,480,\"off\"],[660,900,\"off\"],[1290,1440,\"off\"]", "").replace("630", "0")
        val days = parse(empty).getJSONObject("schedule").getJSONObject("1.1")
        assertFalse(days.has(tomorrow.toString()))
        assertEquals(48, days.getJSONObject(today.toString()).length())
        assertTrue(SLOT_HM.take(SLOTS).all { days.getJSONObject(today.toString()).getInt(it) == 1 })
    }

    @Test fun badFeedKeepsPreviousBodyTimeAndEtag() {
        val good = feed(region(true))
        assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, good, "main") } is Store.Result.Updated)
        val prefs = Prefs(ctx)
        val at = prefs.fetchedAt
        val broken = region(false)
        broken.getJSONObject("schedule").getJSONObject("1.1").getJSONObject(today.toString()).remove("13:00")
        assertTrue(Store.fetch(ctx) { _, tag ->
            assertEquals("main", tag)
            Net.Reply(200, feed(broken), "bad")
        } is Store.Result.Failed)
        assertEquals(at, prefs.fetchedAt)
        assertEquals("main", prefs.etag)
        assertTrue(Store.load(ctx)!!.region("kyiv")!!.days("1.1").single().off[0])
    }

    @Test fun repeatedHttp200ReplacesCache() {
        for (off in listOf(true, false)) {
            assertTrue(Store.fetch(ctx) { _, _ -> Net.Reply(200, feed(region(off)), "$off") } is Store.Result.Updated)
            assertEquals(off, Store.load(ctx)!!.region("kyiv")!!.days("1.1").single().off[0])
        }
    }

    @Test fun sharedMirrorFillsTomorrowWithoutChangingToday() {
        follow()
        val raw = JSONObject(javaClass.getResource("/yasno_kyiv.json")!!.readText())
        for (g in raw.keys()) {
            val group = raw.getJSONObject(g)
            group.put("updatedOn", Instant.ofEpochMilli(now - 2 * STALE_MS).toString())
            group.getJSONObject("today").put("date", today.toString())
            group.getJSONObject("tomorrow").put("date", tomorrow.toString())
        }
        val shared = region(false)
        shared.getJSONObject("schedule").getJSONObject("1.1").put(tomorrow.toString(), slots(true))
        Backup.refresh(ctx, null, true) { url, _ ->
            if (url == Yasno.Region.KYIV.url) raw.toString() else feed(shared)
        }
        val days = Backup.load(ctx).single().days("1.1")
        assertEquals(listOf(today, tomorrow), days.map { it.date })
        assertFalse(days.first().off[0])
        assertTrue(days.first().off[17])
        assertTrue(days.last().off[0])
        assertFalse(Prefs(ctx).isStale("kyiv", "1.2"))
    }
}
