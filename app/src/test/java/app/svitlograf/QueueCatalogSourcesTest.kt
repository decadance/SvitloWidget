package app.svitlograf

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.testing.WorkManagerTestInitHelper
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// Synthetic tables. Do not derive status, date or operator identity from the implementation.
internal object SourceFixtures {
    val ids = mapOf(
        "kiivska-oblast" to "kyiv-region", "odeska-oblast" to "odesa", "kyiv" to "kyiv",
        "dnipropetrovska-oblast" to "dnipro", "dnipro-cek" to "dnipro", "dnipro-dnem" to "dnipro",
        "lvivska-oblast" to "Lviv", "poltavska-oblast" to "Poltava", "cherkaska-oblast" to "Cherkasy",
        "chernihivska-oblast" to "Chernihivoblenergo", "kharkivska-oblast" to "Kharkiv",
        "khmelnytska-oblast" to "Khmelnytskoblenerho", "ivano-frankivska-oblast" to "Ivano-Frankivsk",
        "rivnenska-oblast" to "Rivne", "ternopilska-oblast" to "Ternopil", "zakarpatska-oblast" to "Uzhhorod",
        "zaporizka-oblast" to "Zaporizhzhia", "zhytomyrska-oblast" to "Zhytomyr", "vinnitska-oblast" to "vinnytsia",
    )

    fun fact(region: String, day: LocalDate, groups: List<String>, value: String = "no"): JSONObject {
        val rows = JSONObject()
        for (group in groups) rows.put("GPV$group", JSONObject().apply { for (h in 1..24) put(h.toString(), value) })
        val key = day.atStartOfDay(KYIV).toEpochSecond().toString()
        return JSONObject().put("regionId", region).put("lastUpdated", Instant.now().minusSeconds(5).toString())
            .put("fact", JSONObject().put("data", JSONObject().put(key, rows)))
    }

    fun table(day: LocalDate, first: String = "в"): String = buildString {
        val fmt = DateTimeFormatter.ofPattern("dd.MM.uuuu", Locale.ROOT)
        append("<div id=\"gsv_actual\">Сторінку відкрито ${LocalDate.now(KYIV).format(fmt)}</div>")
        append("<div id=\"gsv\" highlight=\"0\"><ul><p>${day.format(fmt)}\n</p>")
        for (i in 1..12) append("<li id=\"grp$i\" data-id=\"$i\">Група<b>$i</b></li>")
        append("<p></p></ul><div><p>")
        for (hour in 0..23) {
            val hh = hour.toString().padStart(2, '0')
            append("<u><b>$hh<em>:00</em></b>")
            if (hour == 23) append("<b>00<em>:00</em></b>")
            append("<u>$hh<em>:30</em></u></u>")
        }
        append("</p>")
        for (i in 1..12) {
            append("<div id=\"inf$i\" data-id=\"$i\"><u>$first</u>")
            repeat(47) { append("<u>в</u>") }
            append("</div>")
        }
        append("</div></div>")
    }

    fun primary(id: String, group: String, emergency: Boolean = false): String {
        val date = LocalDate.now(KYIV).toString()
        val slots = JSONObject()
        for (i in 0 until 48) slots.put(String.format(Locale.ROOT, "%02d:%02d", i / 2, i % 2 * 30), 1)
        val r = JSONObject().put("cpu", id).put("emergency", emergency)
            .put("schedule", JSONObject().put(group, JSONObject().put(date, slots)))
        if (id == "dnipro-cek") r.put("name_ua", "м. Дніпро (ЦЕК)").put("name_en", "Dnipro City (CEK)")
        return JSONObject().put("date_today", date).put("regions", JSONArray().put(r)).toString()
    }
}

@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [32])
class QueueCatalogSourcesTest(private val id: String, csv: String) {
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun inventory() = QueueCatalogRegionsTest.inventory()
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val now = LocalDateTime.now(KYIV)
    private val day = now.toLocalDate()
    private val groups = csv.split(',')
    private val group = groups.last()
    private val place = Place(1, "QA", id, group, notifyChanges = false, notifyBefore = true)
    private val other = if (id == "dnipro-cek") "dnipropetrovska-oblast" else "dnipro-cek"

    @Before fun cold() {
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx, Configuration.Builder().build())
        ctx.getSharedPreferences(Prefs.NAME, 0).edit().clear().commit()
        listOf("feed", "volyn", "backup", "held").forEach { File(ctx.filesDir, "$it.json").delete() }
        assertNull(Store.load(ctx))
        Prefs(ctx).apply { updatePlace(place); bindWidget(718, place.id) }
    }

    private fun sync(body: String?, date: LocalDate? = null, broken: Boolean = false): Boolean {
        val src = Backup.SOURCES.singleOrNull { it.id == id }
        val payload = when {
            date == null || id == Volyn.ID -> null
            id == Chernivtsi.ID -> SourceFixtures.table(date).let { if (broken) it.replaceFirst("<u>в</u>", "") else it }
            else -> SourceFixtures.fact(SourceFixtures.ids.getValue(id), date, groups).toString().let {
                if (broken) it.replaceFirst("\"24\":\"no\"", "\"24\":\"bad\"") else it
            }
        }
        return Store.sync(ctx, primary = { _, _ ->
            Net.Reply(200, body ?: throw UnknownHostException(), "fixture")
        }, regional = { url, _ ->
            if (url == src?.url && payload != null) payload else throw UnknownHostException()
        }, volynSync = { context, main ->
            Volyn.sync(context, main, pictures = { _, _, _ -> emptyMap() }, site = {
                if (date == null) emptyMap() else {
                    val span = if (broken) "bad" else "00:00-24:00"
                    Volyn.parseSite("<td>$group</td><td>$date</td><td>$span<br></td>").filterKeys { it == day }
                }
            })
        })
    }

    private fun check(power: Power) {
        val prefs = Prefs(ctx)
        assertEquals(place, prefs.places.single())
        assertTrue(prefs.isBound(718))
        assertEquals(place, prefs.placeForWidget(718))
        assertEquals(listOf(718), prefs.widgetsFor(place.id))
        val region = Store.load(ctx)?.region(id)
        val snap = prefs.displaySnapshot(region, group, now)
        assertEquals(power, snap.power)
        if (power == Power.UNKNOWN) assertNull(snap.nextChange)
        if (power == Power.OFF) assertTrue(snap.today!!.off.all { it })
        if (power == Power.ON) assertTrue(snap.today!!.off.none { it })
    }

    @Test fun missingPrimaryFallsBackAndRecovers() {
        assertFalse(sync(null))
        check(Power.UNKNOWN)
        Prefs(ctx).volynSiteAt = 0L
        assertTrue(sync("", day))
        check(Power.OFF)
        val cache = File(ctx.filesDir, if (id == Volyn.ID) "volyn.json" else "backup.json")
        val restored = Parser.parse(cache.readText()).region(id)!!.days(group).single()
        assertEquals(day, restored.date)
        assertTrue(restored.off.all { it })
        sync(null)
        check(Power.OFF)
        assertTrue(sync(SourceFixtures.primary(id, group)))
        check(Power.ON)
        if (id == "dnipro-cek") {
            val region = Store.load(ctx)!!.region(id)!!
            assertEquals("Дніпропетровська область (ЦЕК)", region.name("uk"))
            assertEquals("Dnipropetrovsk Region (CEK)", region.name("en"))
            assertEquals("dnipro-cek_6.2", place.scheduleKey)
        }
    }

    @Test fun oldBrokenAndEmergencyNeverGiveAllClear() {
        val unrelated = SourceFixtures.primary(other, "1.1")
        assertFalse(sync(unrelated, day.minusDays(1)))
        check(Power.UNKNOWN)
        Prefs(ctx).volynSiteAt = 0L
        assertFalse(sync(unrelated, day, broken = true))
        check(Power.UNKNOWN)
        assertTrue(sync(SourceFixtures.primary(id, group, emergency = true), day))
        check(Power.UNKNOWN)
        assertTrue(Store.load(ctx)!!.region(id)!!.emergency)
        assertTrue(sync(SourceFixtures.primary(id, group)))
        check(Power.ON)
    }
}
