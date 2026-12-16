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

    private val HOUR_KEYS = Array(24) { (it + 1).toString() }
    private val HOUR_00 = Array(24) { SLOT_HM[it * 2] }
    private val HOUR_30 = Array(24) { SLOT_HM[it * 2 + 1] }
    private val EMERG_CANCEL = arrayOf("скасовано", "відновлено", "повертаємось до графіків")
    private val EMERG_WORDS = arrayOf("екстрені", "аварійні")
    private val EMERG_LOCAL = arrayOf("районі", "громаді", "частині", "населеному пункті")

    private fun file(ctx: Context) = File(ctx.filesDir, "backup.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    private class Cached(val stamp: Long, val regions: List<RegionData>, val at: Map<String, Long>, val override: Set<String>)

    @Volatile private var cache: Cached? = null

    private fun read(ctx: Context): Cached? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.stamp == s }?.let { return it }
        return runCatching {
            val parsed = Parser.parseBackup(file(ctx).readText())
            Cached(s, parsed.regions, parsed.at, parsed.overrides)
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
        val needed = ArrayList<Pair<Source, Boolean>>()
        for (s in SOURCES) {
            val missing = base?.region(s.id) == null
            val override = frozen && !missing && s.id in used
            if (missing || override) needed.add(s to override)
        }
        val urlsToFetch = needed.mapNotNull { (s, _) ->
            val prev = oldById[s.id]
            if (prev != null && s.id !in used) null else s.url
        }.distinct()
        val bodies = java.util.concurrent.ConcurrentHashMap<String, JSONObject>()
        if (urlsToFetch.size > 1) {
            val pool = java.util.concurrent.Executors.newFixedThreadPool(minOf(4, urlsToFetch.size))
            try {
                urlsToFetch.map { url ->
                    pool.submit {
                        runCatching { JSONObject(String(get(url), Charsets.UTF_8)) }.getOrNull()?.let { bodies[url] = it }
                    }
                }.forEach { runCatching { it.get() } }
            } finally {
                pool.shutdown()
            }
        } else if (urlsToFetch.size == 1) {
            val url = urlsToFetch[0]
            runCatching { JSONObject(String(get(url), Charsets.UTF_8)) }.getOrNull()?.let { bodies[url] = it }
        }
        val out = linkedMapOf<String, JSONObject>()
        for ((s, override) in needed) {
            val prev = oldById[s.id]
            // A missing region nobody follows is read once, so it shows in the picker.
            val fresh = if (prev != null && s.id !in used) null else runCatching {
                convert(s, bodies[s.url]!!, prev, today, now)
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
        val tsKeys = data.keys()
        while (tsKeys.hasNext()) {
            val ts = tsKeys.next()
            val date = Instant.ofEpochSecond(ts.toLong()).atZone(KYIV).toLocalDate()
            if (date >= today) current = true
            val dateStr = date.toString()
            val groups = data.getJSONObject(ts)
            val gKeys = groups.keys()
            while (gKeys.hasNext()) {
                val gpv = gKeys.next()
                val hours = groups.getJSONObject(gpv)
                val slots = JSONObject()
                var before = "yes"
                for (h in 0 until 24) {
                    val v = hours.optString(HOUR_KEYS[h])
                    val a: Int
                    val b: Int
                    when (v) {
                        "no" -> { a = 2; b = 2 }
                        "first" -> { a = 2; b = 1 }
                        "second" -> { a = 1; b = 2 }
                        // "Maybe" in the second half: the first half still continues an outage (always in Poltava).
                        "msecond" -> { a = if (s.poltava || before == "no") 2 else 1; b = 1 }
                        else -> { a = 1; b = 1 } // yes, mfirst, maybe
                    }
                    slots.put(HOUR_00[h], a)
                    slots.put(HOUR_30[h], b)
                    before = v
                }
                val g = if (gpv.startsWith("GPV")) gpv.substring(3) else gpv
                (sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }).put(dateStr, slots)
            }
        }
        if (sched.length() == 0) error("no schedule")
        var kept = false
        val prevSched = prev?.optJSONObject("schedule")
        if (prevSched != null) {
            val todayStr = today.toString()
            val pgKeys = prevSched.keys()
            while (pgKeys.hasNext()) {
                val g = pgKeys.next()
                val days = prevSched.getJSONObject(g)
                val dKeys = days.keys()
                while (dKeys.hasNext()) {
                    val d = dKeys.next()
                    val date = Parser.parseIsoDateFast(d) ?: LocalDate.parse(d)
                    if (date < today && d < todayStr) continue
                    if (date < today) continue
                    val dst = sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }
                    if (!dst.has(d)) { dst.put(d, days.get(d)); kept = true }
                }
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
        for (w in EMERG_CANCEL) if (w in t) return false
        var hasWord = false
        for (w in EMERG_WORDS) if (w in t) { hasWord = true; break }
        if (!hasWord) return false
        if ("укренерго" in t && "екстрені" in t) return true
        for (w in EMERG_LOCAL) if (w in t) return false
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
