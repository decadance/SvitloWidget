package app.svitlograf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate

/**
 * Backup for every region of the main feed. The feed only gathers other projects' data in one file, so when it
 * drops a region or stops updating, the app reads the region from the project the feed takes it from
 * (OE_OUTAGE_DATA, the Vinnytsia parser) or from an independent scraper (outage-data-ua for DTEK, the CEK parser).
 * All of them publish DTEK's "fact" format. The main feed wins as soon as it has the region again and is current.
 */
object Backup {
    private const val OE = "https://raw.githubusercontent.com/yaroslav2901/OE_OUTAGE_DATA/main/data/"
    private const val DTEK = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/"

    class Source(val url: String, val id: String, val uk: String, val en: String, val poltava: Boolean = false)

    val SOURCES = listOf(
        Source(DTEK + "kyiv-region.json", "kiivska-oblast", "Київська область", "Kyiv Region"),
        Source(DTEK + "odesa.json", "odeska-oblast", "Одеська область", "Odesa Region"),
        Source(DTEK + "dnipro.json", "dnipropetrovska-oblast", "Дніпропетровська область", "Dnipropetrovsk Region"),
        Source(DTEK + "kyiv.json", "kyiv", "Київ", "Kyiv"),
        Source(DTEK + "dnipro.json", "dnipro-dnem", "м. Дніпро (ДнЕМ)", "Dnipro City (DNEM)"),
        Source("https://raw.githubusercontent.com/szheliab/DNIPRO_CEK_PARSER/main/out/cek.json", "dnipro-cek", "м. Дніпро (ЦЕК)", "Dnipro City (CEK)"),
        Source(OE + "Lvivoblenerho.json", "lvivska-oblast", "Львівська область", "Lviv Region"),
        Source(OE + "Poltavaoblenergo.json", "poltavska-oblast", "Полтавська", "Poltava", poltava = true),
        Source(OE + "Cherkasyoblenergo.json", "cherkaska-oblast", "Черкаська область", "Cherkasy Region"),
        Source(OE + "Chernihivoblenergo.json", "chernihivska-oblast", "Чернігівська область", "Chernihiv Region"),
        Source(OE + "Kharkivoblenerho.json", "kharkivska-oblast", "Харківська область", "Kharkiv Region"),
        Source(OE + "Khmelnytskoblenerho.json", "khmelnytska-oblast", "Хмельницька область", "Khmelnytskyi Region"),
        Source(OE + "Prykarpattiaoblenerho.json", "ivano-frankivska-oblast", "Івано-Франківська область", "Ivano-Frankivsk Region"),
        Source(OE + "Rivneoblenergo.json", "rivnenska-oblast", "Рівненська область", "Rivne Region"),
        Source(OE + "Ternopiloblenerho.json", "ternopilska-oblast", "Тернопільська область", "Ternopil Region"),
        Source(OE + "Zakarpattiaoblenerho.json", "zakarpatska-oblast", "Закарпатська область", "Zakarpattia Region"),
        Source(OE + "Zaporizhzhiaoblenergo.json", "zaporizka-oblast", "Запорізька область", "Zaporizhzhia Region"),
        Source(OE + "Zhytomyroblenergo.json", "zhytomyrska-oblast", "Житомирська область", "Zhytomyr Region"),
        Source("https://raw.githubusercontent.com/vn-progr/gpv-voe-vinnytsia/main/data/Vinnytsiaoblenerho.json", "vinnitska-oblast", "Вінницька область", "Vinnytsia Region"),
    )

    private fun file(ctx: Context) = File(ctx.filesDir, "backup.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    private class Cached(val stamp: Long, val regions: List<RegionData>, val at: Map<String, Long>, val override: Set<String>)

    @Volatile private var cache: Cached? = null

    private fun read(ctx: Context): Cached? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.stamp == s }?.let { return it }
        return runCatching {
            val text = file(ctx).readText()
            val arr = JSONObject(text).getJSONArray("regions")
            val objs = (0 until arr.length()).map { arr.getJSONObject(it) }
            Cached(s, Parser.parse(text).regions,
                objs.associate { it.optString("cpu") to it.optLong("fetched_at") },
                objs.filter { it.optBoolean("override") }.map { it.optString("cpu") }.toSet())
        }.getOrNull()?.also { cache = it }
    }

    fun load(ctx: Context): List<RegionData> = read(ctx)?.regions.orEmpty()

    /** Regions the backup shows instead of the feed's own copy, because the feed stopped updating. */
    fun overrides(ctx: Context): Set<String> = read(ctx)?.override.orEmpty()

    /** When the backup last read [region] successfully; null when the backup does not serve it. */
    fun fetchedAt(ctx: Context, region: String?): Long? = region?.let { read(ctx)?.at?.get(it) }

    /** Backup regions fill in what the feed lacks, and replace the [override] ones. */
    fun merge(base: Feed?, extra: List<RegionData>, override: Set<String> = emptySet()): Feed? {
        if (extra.isEmpty()) return base
        val byId = extra.associateBy { it.id }
        val replaced = base?.regions.orEmpty().map { r -> byId[r.id]?.takeIf { r.id in override } ?: r }
        val add = extra.filter { base?.region(it.id) == null }
        return if (base != null && add.isEmpty() && override.none { base.region(it) != null && byId[it] != null }) base
        else Feed(replaced + add)
    }

    /**
     * Refreshes the backup for regions the main feed lacks, or for all followed regions when the feed is [frozen];
     * true when the stored schedule changed. Keeps the last good data on any failure.
     */
    fun sync(ctx: Context, base: Feed?, frozen: Boolean): Boolean {
        val f = File(ctx.filesDir, "dtek.json")
        if (f.exists()) f.delete()
        val dst = file(ctx)
        val old = runCatching { if (dst.exists()) JSONObject(dst.readText()) else null }.getOrNull()
        val oldById = old?.optJSONArray("regions")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .orEmpty().associateBy { it.optString("cpu") }
        val used = Prefs(ctx).places.mapNotNull { it.region }.toSet()
        val today = LocalDate.now(KYIV)
        val now = System.currentTimeMillis()
        val bodies = mutableMapOf<String, JSONObject?>()
        val out = linkedMapOf<String, JSONObject>()
        for (s in SOURCES) {
            val missing = base?.region(s.id) == null
            val override = frozen && !missing && s.id in used
            if (!missing && !override) continue
            val prev = oldById[s.id]
            // A missing region nobody follows is read once, so it shows in the picker.
            val fresh = if (prev != null && s.id !in used) null else runCatching {
                val src = bodies.getOrPut(s.url) { runCatching { JSONObject(String(get(s.url), Charsets.UTF_8)) }.getOrNull() }
                convert(s, src!!, prev, today, now)
            }.getOrNull()
            (fresh ?: prev)?.let { out[s.id] = it.put("override", override) }
        }
        if (out.isEmpty()) {
            if (!dst.exists()) return false
            dst.delete()
            return true
        }
        val json = JSONObject().put("regions", JSONArray(out.values)).toString()
        if (dst.exists() && runCatching { dst.readText() }.getOrNull() == json) return false
        val tmp = File(ctx.filesDir, "backup.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(dst)) { tmp.copyTo(dst, overwrite = true); tmp.delete() }
        return true
    }

    /**
     * One region in the feed's own format, plus "fetched_at": when the source was last current.
     * Converted like the main feed does it. Days from [today] on that [prev] had and the source dropped are kept;
     * then, or when the source has nothing for today or reports a failed scrape, the time does not move on.
     */
    fun convert(s: Source, src: JSONObject, prev: JSONObject?, today: LocalDate, now: Long): JSONObject {
        val data = src.getJSONObject("fact").getJSONObject("data")
        val sched = JSONObject()
        var current = false
        for (ts in data.keys()) {
            val date = Instant.ofEpochSecond(ts.toLong()).atZone(KYIV).toLocalDate()
            if (date >= today) current = true
            val groups = data.getJSONObject(ts)
            for (gpv in groups.keys()) {
                val hours = groups.getJSONObject(gpv)
                val slots = JSONObject()
                var before = "yes"
                for (h in 0 until 24) {
                    val v = hours.optString((h + 1).toString())
                    val (a, b) = when (v) {
                        "no" -> 2 to 2
                        "first" -> 2 to 1
                        "second" -> 1 to 2
                        // "Maybe" in the second half: the first half still continues an outage (always in Poltava).
                        "msecond" -> (if (s.poltava || before == "no") 2 else 1) to 1
                        else -> 1 to 1 // yes, mfirst, maybe
                    }
                    slots.put("%02d:00".format(java.util.Locale.US, h), a)
                    slots.put("%02d:30".format(java.util.Locale.US, h), b)
                    before = v
                }
                val g = gpv.removePrefix("GPV")
                (sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }).put(date.toString(), slots)
            }
        }
        if (sched.length() == 0) error("no schedule")
        var kept = false
        val prevSched = prev?.optJSONObject("schedule")
        for (g in prevSched?.keys()?.asSequence().orEmpty()) {
            val days = prevSched!!.getJSONObject(g)
            for (d in days.keys()) {
                if (LocalDate.parse(d) < today) continue
                val dst = sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }
                if (!dst.has(d)) { dst.put(d, days.get(d)); kept = true }
            }
        }
        val status = src.optJSONObject("lastUpdateStatus")
        val ok = status == null || status.optBoolean("ok")
        val at = runCatching { Instant.parse(status!!.getString("at")).toEpochMilli() }.getOrNull() ?: now
        val prevAt = prev?.optLong("fetched_at") ?: 0L
        val fetched = if (ok && current && !kept) maxOf(at, prevAt) else prevAt
        return JSONObject()
            .put("cpu", s.id)
            .put("name_ua", s.uk)
            .put("name_en", s.en)
            .put("emergency", emergency(src.optJSONObject("attention")?.optString("text").orEmpty()))
            .put("fetched_at", fetched)
            .put("schedule", sched)
    }

    /** Same idea as the main feed's check: emergency outages announced for the whole region, not one village. */
    fun emergency(text: String): Boolean {
        val t = text.lowercase()
        if (t.isBlank()) return false
        if (listOf("скасовано", "відновлено", "повертаємось до графіків").any { it in t }) return false
        if (listOf("екстрені", "аварійні").none { it in t }) return false
        if ("укренерго" in t && "екстрені" in t) return true
        if (listOf("районі", "громаді", "частині", "населеному пункті").any { it in t }) return false
        return true
    }

    private fun get(url: String): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 20_000
            conn.setRequestProperty("User-Agent", "svitlograf-android")
            if (conn.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conn.responseCode}")
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
