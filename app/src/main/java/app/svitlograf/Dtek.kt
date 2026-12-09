package app.svitlograf

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate

/**
 * Backup for the DTEK regions (Kyiv Oblast, Odesa, Dnipropetrovsk Oblast, Kyiv city): when the main feed lacks one,
 * it is read from uapowerguardkit/outage-data-ua, which scrapes the same DTEK pages on its own.
 * The main feed wins as soon as it has the region again.
 */
object Dtek {
    private const val BASE = "https://raw.githubusercontent.com/uapowerguardkit/outage-data-ua/main/data/"

    class Source(val file: String, val id: String, val uk: String, val en: String)

    val SOURCES = listOf(
        Source("kyiv-region", "kiivska-oblast", "Київська область", "Kyiv Region"),
        Source("odesa", "odeska-oblast", "Одеська область", "Odesa Region"),
        Source("dnipro", "dnipropetrovska-oblast", "Дніпропетровська область", "Dnipropetrovsk Region"),
        Source("kyiv", "kyiv", "Київ", "Kyiv"),
    )

    private fun file(ctx: Context) = File(ctx.filesDir, "dtek.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    @Volatile private var cache: Triple<Long, List<RegionData>, Map<String, Long>>? = null

    private fun read(ctx: Context): Triple<Long, List<RegionData>, Map<String, Long>>? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.first == s }?.let { return it }
        return runCatching {
            val text = file(ctx).readText()
            val arr = JSONObject(text).getJSONArray("regions")
            val at = (0 until arr.length()).map { arr.getJSONObject(it) }.associate { it.optString("cpu") to it.optLong("fetched_at") }
            Triple(s, Parser.parse(text).regions, at)
        }.getOrNull()?.also { cache = it }
    }

    fun load(ctx: Context): List<RegionData> = read(ctx)?.second.orEmpty()

    /** When the backup last read [region] successfully; null when the backup does not serve it. */
    fun fetchedAt(ctx: Context, region: String?): Long? = region?.let { read(ctx)?.third?.get(it) }

    /** Backup regions fill in only what the feed lacks. */
    fun merge(base: Feed?, extra: List<RegionData>): Feed? {
        val add = extra.filter { base?.region(it.id) == null }
        return when {
            add.isEmpty() -> base
            base == null -> Feed(add)
            else -> Feed(base.regions + add)
        }
    }

    /**
     * Refreshes the backup for regions the main feed lacks; true when the stored schedule changed.
     * Keeps the last good data on any failure.
     */
    fun sync(ctx: Context, base: Feed?): Boolean {
        val f = file(ctx)
        val old = runCatching { if (f.exists()) JSONObject(f.readText()) else null }.getOrNull()
        val oldById = old?.optJSONArray("regions")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } }
            .orEmpty().associateBy { it.optString("cpu") }
        val used = Prefs(ctx).places.mapNotNull { it.region }.toSet()
        val today = LocalDate.now(KYIV)
        val out = linkedMapOf<String, JSONObject>()
        for (s in SOURCES) {
            if (base?.region(s.id) != null) continue
            val prev = oldById[s.id]
            // A region nobody follows is read once, so it shows in the picker.
            val fresh = if (prev != null && s.id !in used) null else runCatching {
                convert(s, JSONObject(String(get(BASE + s.file + ".json"), Charsets.UTF_8)), prev, today)
            }.getOrNull()
            (fresh ?: prev)?.let { out[s.id] = it }
        }
        if (out.isEmpty()) {
            if (!f.exists()) return false
            f.delete()
            return true
        }
        val json = JSONObject().put("regions", org.json.JSONArray(out.values)).toString()
        if (f.exists() && runCatching { f.readText() }.getOrNull() == json) return false
        val tmp = File(ctx.filesDir, "dtek.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        return true
    }

    /**
     * One region of outage-data-ua in the feed's own format, plus "fetched_at": when its scraper last succeeded.
     * Days from [today] on that [prev] had and the source dropped are kept, and then the time does not move on.
     */
    fun convert(s: Source, src: JSONObject, prev: JSONObject?, today: LocalDate): JSONObject {
        val data = src.getJSONObject("fact").getJSONObject("data")
        val sched = JSONObject()
        for (ts in data.keys()) {
            val date = Instant.ofEpochSecond(ts.toLong()).atZone(KYIV).toLocalDate()
            val groups = data.getJSONObject(ts)
            for (gpv in groups.keys()) {
                val hours = groups.getJSONObject(gpv)
                val slots = JSONObject()
                for (h in 0 until 24) {
                    val (a, b) = when (hours.optString((h + 1).toString())) {
                        "no" -> 2 to 2
                        "first" -> 2 to 1
                        "second" -> 1 to 2
                        else -> 1 to 1 // yes, and the "maybe" grey zones (mfirst, msecond, maybe)
                    }
                    slots.put("%02d:00".format(java.util.Locale.US, h), a)
                    slots.put("%02d:30".format(java.util.Locale.US, h), b)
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
        val ok = status?.optBoolean("ok") == true
        val at = runCatching { Instant.parse(status!!.getString("at")).toEpochMilli() }.getOrNull()
        val prevAt = prev?.optLong("fetched_at") ?: 0L
        val fetched = if (ok && at != null && !kept) maxOf(at, prevAt) else prevAt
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
