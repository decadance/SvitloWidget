package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QueueCatalogReliabilityTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val today = LocalDate.now(KYIV)
    private val now = System.currentTimeMillis()
    private val checked = Instant.ofEpochMilli(now - 5000).toString()
    private val pairs = (1..6).flatMap { listOf("$it.1", "$it.2") }
    private val dnem = (1..18).map { "$it.1" }
    private fun source(id: String) = Backup.SOURCES.single { it.id == id }

    @Test fun operatorDateAndAllTwelveRowsAreRequired() {
        val html = SourceFixtures.table(today, "з")
        fun parse(value: String) = Chernivtsi.official(value, today, now).getJSONObject("schedule")
        val values = parse(html)
        assertEquals(12, values.length())
        for (group in 1..12) {
            val slots = values.getJSONObject(group.toString()).getJSONObject(today.toString())
            assertEquals(48, slots.length())
            assertEquals(1, slots.getInt("00:00"))
            assertEquals(2, slots.getInt("00:30"))
            assertEquals(2, slots.getInt("23:30"))
        }
        for (broken in listOf(
            SourceFixtures.table(today.minusDays(1)), SourceFixtures.table(today.plusDays(1)),
            html.replace("inf12", "inf11"), html.replace("data-id=\"12\"", "data-id=\"0\""),
            html.replaceFirst("<u>з</u>", ""), html.replaceFirst("<u>з</u>", "<u>в</u><u>в</u>"),
            html.replaceFirst("<u>з</u>", "<u>3</u>"), html.replaceFirst("з", "\uFFFD"),
            html.replace("11<em>:30", "10<em>:30"), html + html,
        )) assertTrue(runCatching { parse(broken) }.isFailure)
        val uncertain = parse(html.replaceFirst("<u>з</u>", "<u>мз</u>"))
        assertEquals(11, uncertain.length())
        assertFalse(uncertain.has("1"))
    }

    @Test fun chernivtsiGroupDaysAreIndependent() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        val prefs = Prefs(ctx)
        val id = Chernivtsi.ID
        val place = prefs.places.first().copy(region = id, group = "1", notifyChanges = false, notifyBefore = false)
        prefs.updatePlace(place)
        val tomorrow = today.plusDays(1)
        fun sync(current: String, next: String): RegionData {
            Store.sync(ctx, primary = { _, _ -> Net.Reply(200, "", null) }, regional = { url, _ ->
                when (url) {
                    Chernivtsi.URL -> current + "?next"
                    Chernivtsi.URL + "?next" -> next
                    else -> error("unexpected URL")
                }
            }, volynSync = { _, _ -> false })
            assertEquals(place, Prefs(ctx).places.single())
            val region = Store.load(ctx)!!.region(id)!!
            assertEquals(listOf(today, tomorrow), region.days("2").map { it.date })
            assertTrue(region.days("2").all { it.off.size == 48 })
            return region
        }
        fun uncertain(day: LocalDate) = SourceFixtures.table(day).replaceFirst("<u>в</u>", "<u>мз</u>")
        val first = sync(uncertain(today), SourceFixtures.table(tomorrow, "з"))
        val snapshot = prefs.displaySnapshot(first, "1", LocalDateTime.now(KYIV))
        assertEquals(Power.UNKNOWN, snapshot.power)
        assertNull(snapshot.today)
        assertNull(snapshot.nextChange)
        assertTrue(prefs.disputed(id, "1"))
        assertFalse(prefs.disputed(id, "2"))
        assertEquals(listOf(tomorrow), first.days("1").map { it.date })
        assertEquals(tomorrow, snapshot.tomorrow!!.date)
        assertEquals("0" + "1".repeat(47), snapshot.tomorrow.signature)

        // A new conditional row also supersedes a definite row cached for that date.
        val second = sync(SourceFixtures.table(today), uncertain(tomorrow))
        assertEquals(listOf(today), second.days("1").map { it.date })
        assertEquals("1".repeat(48), second.days("1").single().signature)
        assertFalse(prefs.disputed(id, "1"))
        assertEquals(Power.OFF, prefs.displaySnapshot(second, "1", LocalDateTime.now(KYIV)).power)
        val third = sync(uncertain(today), SourceFixtures.table(tomorrow))
        assertEquals(listOf(tomorrow), third.days("1").map { it.date })
        assertEquals(Power.UNKNOWN, prefs.displaySnapshot(third, "1", LocalDateTime.now(KYIV)).power)
    }

    private fun reserve(day: LocalDate, marker: String = "0") = JSONObject()
        .put("region", "chernivtsi").put("updated", checked).put("checked", checked)
        .put("days", JSONObject().put(day.toString(), JSONObject().apply {
            for (i in 1..12) put(i.toString(), marker + "1".repeat(47))
        }))

    @Test fun reserveRequiresCurrentChecksAndUnambiguousSlots() {
        fun read(data: JSONObject) = Chernivtsi.reserve(data, today, now).getJSONObject("schedule")
        for (bad in listOf(reserve(today.minusDays(1)), reserve(today, "2"), reserve(today, ""),
            reserve(today).put("checked", Instant.ofEpochMilli(now + 1).toString()),
            reserve(today).put("checked", Instant.ofEpochMilli(now - STALE_MS - 1).toString()),
            reserve(today).put("region", "chernihiv"), reserve(today).apply {
                getJSONObject("days").getJSONObject(today.toString()).remove("12")
            })) assertTrue(runCatching { read(bad) }.isFailure)
        assertEquals(0, read(reserve(today, "3")).length())
        val result = Chernivtsi.fetch(ctx, today, now) { url ->
            if (url == Chernivtsi.URL) error("HTTP 403")
            require(url == Chernivtsi.RESERVE)
            reserve(today).toString()
        }!!
        val slots = result.getJSONObject("schedule").getJSONObject("12").getJSONObject(today.toString())
        assertEquals(2, slots.getInt("00:00"))
        assertEquals(1, slots.getInt("00:30"))
        val repeated = Chernivtsi.fetch(ctx, today, now) { SourceFixtures.table(today) + "?next" }!!
        assertEquals(1, repeated.getJSONObject("schedule").getJSONObject("1").length())
        val both = Chernivtsi.fetch(ctx, today, now) { url ->
            if (url.endsWith("?next")) SourceFixtures.table(today.plusDays(1), "з") else SourceFixtures.table(today) + "?next"
        }!!.getJSONObject("schedule").getJSONObject("1")
        assertEquals(2, both.getJSONObject(today.toString()).getInt("00:00"))
        assertEquals(1, both.getJSONObject(today.plusDays(1).toString()).getInt("00:00"))
    }

    @Test fun cekAndDtekCannotExchangeDaysOrHints() {
        val cek = source("dnipro-cek")
        val area = source("dnipropetrovska-oblast")
        val city = source("dnipro-dnem")
        assertEquals("Дніпропетровська область (ДТЕК)", area.uk)
        assertEquals("Дніпропетровська область (ЦЕК)", cek.uk)
        assertEquals(303, Yasno.Region.of(cek.id)!!.dso)
        assertEquals(301, Yasno.Region.of(city.id)!!.dso)
        assertEquals("https://gpv-ua.com/dnipropetrovska-oblast/tsek", Gpv.url(cek.id))
        val viaCek = SourceFixtures.fact("dnipro", today, pairs).put("meta", JSONObject().put("emergency", true))
        val viaDtek = SourceFixtures.fact("dnipro", today, dnem)
        val prefs = Prefs(ctx)
        prefs.updatePlace(prefs.places.first().copy(region = area.id, group = "6.1"))
        val main = Parser.parse(SourceFixtures.primary(area.id, "6.1"))
        Backup.refresh(ctx, main, false) { _, _ -> viaDtek.put("meta", JSONObject().put("emergency", true)).toString() }
        assertTrue(Prefs(ctx).disputed(area.id, "6.1"))
        assertFalse(Prefs(ctx).disputed(cek.id, "6.1"))
        Backup.refresh(ctx, main, false) { _, _ -> viaDtek.put("meta", JSONObject().put("emergency", false)).toString() }
        assertFalse(Prefs(ctx).disputed(area.id, "6.1"))
        val data = Backup.regionalFact(cek, viaCek, today, now, false)
        assertTrue(data.getBoolean("emergency"))
        assertTrue(data.getJSONObject("schedule").has("6.2"))
        assertTrue(runCatching { Backup.regionalFact(cek, viaDtek, today, now, false) }.isFailure)
        for (dtek in listOf(area, city)) {
            assertFalse("6.2" in QueueCatalog.groups(null, dtek.id))
            assertTrue(runCatching { Backup.regionalFact(dtek, viaCek, today, now, false) }.isFailure)
            val manual = Place(2, "QA", cek.id, "6.2", channel = "test")
            val hint = Svitlobot.State("test", "QA", 1L, null, null, dtek.id, "6.1", emptyList(), null)
            assertEquals(manual, QueueCatalog.applyHint(manual, hint))
            val pending = manual.copy(group = null)
            assertEquals(pending, QueueCatalog.applyHint(pending, hint))
        }
    }

    private fun page(slug: String, interval: String, tomorrow: String = "unknown") = """
        <script data-page="app" type="application/json">{"component":"Region","props":{
        "region":{"slug":"$slug","health":{"status":"ok","stale":false,"succeededAt":"$checked"}},
        "groups":[{"group":"1.1","days":[
        {"date":"$today","status":"scheduled","intervals":[[0,30,"$interval"]],"minutesOff":30},
        {"date":"${today.plusDays(1)}","status":"$tomorrow","intervals":[],"minutesOff":0}]}]}}</script>
    """.trimIndent()

    @Test fun independentRegionalChecksDoNotPromoteUncertainty() {
        val sources = mapOf("kharkivska-oblast" to "kharkiv", "zhytomyrska-oblast" to "zhytomyr",
            "chernihivska-oblast" to "chernihiv", "dnipro-cek" to "dnipro-cek", "dnipro-dnem" to "dnipro")
        for ((id, slug) in sources) {
            val s = source(id)
            assertNotNull(Gpv.url(id))
            val answer = Gpv.convert(s, page(slug, "off", "emergency"), today, now)
            assertFalse(answer.getBoolean("emergency"))
            val days = answer.getJSONObject("schedule").getJSONObject("1.1")
            assertEquals(1, days.length())
            assertEquals(2, days.getJSONObject(today.toString()).getInt("00:00"))
            assertTrue(runCatching { Gpv.convert(s, page("other", "off"), today, now) }.isFailure)
            val active = page(slug, "off").replace("scheduled", "emergency")
            assertTrue(Gpv.convert(s, active, today, now).getBoolean("emergency"))
        }
        val s = source("poltavska-oblast")
        val main = Parser.parse(SourceFixtures.primary(s.id, "1.1"))
        val prefs = Prefs(ctx)
        prefs.updatePlace(prefs.places.first().copy(region = s.id, group = "1.1"))
        for (condition in listOf("msecond", "maybe", "mfirst")) {
            val raw = SourceFixtures.fact("Poltava", today, listOf("1.1"), condition)
            val answer = Backup.regionalFact(s, raw, today, now, false)
            assertEquals(0, answer.getJSONObject("schedule").length())
            assertTrue(answer.getJSONObject("conditional").has("1.1"))
        }
        for (kind in listOf("maybe", "off")) {
            Backup.refresh(ctx, main, false) { _, _ -> page("poltava", kind) }
            assertTrue(Prefs(ctx).disputed(s.id, "1.1"))
            assertFalse(prefs.disputed(s.id, "1.2"))
            val snap = prefs.displaySnapshot(main.region(s.id), "1.1", LocalDateTime.now(KYIV))
            assertEquals(Power.UNKNOWN, snap.power)
            assertNull(snap.nextChange)
            assertEquals(R.string.warn_disputed, snap.warning!!.short)
        }
        Backup.refresh(ctx, main, false) { _, _ ->
            page("poltava", "off").replace("""[0,30,"off"]""", "").replace("Off\":30", "Off\":0")
        }
        assertFalse(prefs.disputed(s.id, "1.1"))
    }

    @Test fun partialTablesBadFlagsAndCrossRegionAnswersFailClosed() {
        for (span in listOf("", "невідомо", "00:00-25:00", "00:00-02:15", "00:00-12:00<br>bad")) {
            assertTrue(Volyn.parseSite("<td>1.1</td><td>$today</td><td>$span</td>").isEmpty())
        }
        val valid = SourceFixtures.primary("kyiv", "1.1")
        for (bad in listOf(valid.replace("\"emergency\":false", "\"emergency\":\"?\""),
            valid.replace("\"emergency\":false", "\"emergency\":true,\"emergency\":false"),
            valid.replace("\"00:00\":1", "\"00:01\":1,\"00:00\":1"))) {
            assertTrue(runCatching { Store.parseFresh(bad, null) }.isFailure)
        }
        val raw = SourceFixtures.fact("kyiv-region", today, pairs)
        assertTrue(runCatching { Backup.regionalFact(source("odeska-oblast"), raw, today, now, false) }.isFailure)
        val old = SourceFixtures.fact("odesa", today.minusDays(1), pairs).put("meta", JSONObject().put("emergency", true))
        assertTrue(runCatching { Backup.regionalFact(source("odeska-oblast"), old, today, now, false) }.isFailure)
    }
}
