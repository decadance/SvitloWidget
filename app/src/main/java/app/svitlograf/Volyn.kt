package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.graphics.get
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * Volyn Oblast is missing from the main feed, so it is read from Volynoblenergo directly:
 * the schedule picture of their widget API (main source) or the address search table on energy.volyn.ua.
 */
object Volyn {
    const val ID = "volynska-oblast"
    val GROUPS = (1..6).flatMap { q -> (1..2).map { "$q.$it" } }

    private const val API = "https://api-voe-poweron.inneti.net"
    private const val SITE = "https://energy.volyn.ua/spozhyvacham/perervy-u-elektropostachanni/hrafik-vidkliuchen/"
    private const val BROWSER_UA = "Mozilla/5.0 (Linux; Android 16) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
    private const val SITE_EVERY_MS = 55 * 60_000L

    private fun file(ctx: Context) = File(ctx.filesDir, "volyn.json")

    fun load(ctx: Context): RegionData? = runCatching {
        val f = file(ctx)
        if (!f.exists()) null else Parser.parse(f.readText()).region(ID)
    }.getOrNull()

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    /** The main feed wins as soon as it has Volyn itself. */
    fun merge(base: Feed?, extra: RegionData?): Feed? = when {
        extra == null -> base
        base == null -> Feed(listOf(extra))
        base.region(extra.id) != null -> base
        else -> Feed(base.regions + extra)
    }

    /** Refreshes the cache; true when the stored schedule changed. Keeps the last good data on any failure. */
    fun sync(ctx: Context, base: Feed?): Boolean {
        val prefs = Prefs(ctx)
        val f = file(ctx)
        if (base?.region(ID) != null) {
            if (f.exists()) f.delete()
            prefs.volynFetchedAt = 0
            return false
        }
        if (f.exists() && prefs.places.none { it.region == ID }) return false
        val today = java.time.LocalDateTime.now(KYIV).toLocalDate()
        val now = System.currentTimeMillis()
        val days = runCatching { fromPictures(prefs, load(ctx), today) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: if (now - prefs.volynSiteAt >= SITE_EVERY_MS) {
                prefs.volynSiteAt = now
                runCatching { fromSite(today) }.getOrNull()
            } else null
        days ?: return false
        val old = load(ctx)
        val kept = keep(old, days, today)
        // A day the sources stopped listing stays, and the region turns stale instead of losing it.
        if (kept.size == days.size) prefs.volynFetchedAt = now
        val json = toJson(region(kept))
        if (f.exists() && runCatching { f.readText() }.getOrNull() == json) return false
        val tmp = File(ctx.filesDir, "volyn.json.tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true); tmp.delete() }
        return true
    }

    private fun fromPictures(prefs: Prefs, old: RegionData?, today: LocalDate): Map<LocalDate, Map<String, BooleanArray>> {
        // Newest first, 30 per page (the API ignores order and page size); a busy day may spill to page 2.
        val pages = mutableListOf<String>()
        while (pages.size < 3) {
            val url = "$API/api/archive_gpv_graphs?page=${pages.size + 1}&dateGraph%5Bafter%5D=$today"
            val page = String(http(url, accept = "application/json"), Charsets.UTF_8)
            pages += page
            if (JSONArray(page).length() < 30) break
        }
        val latest = parseArchive(today, pages)
        val seen = prefs.volynPictures
        val out = mutableMapOf<LocalDate, Map<String, BooleanArray>>()
        for ((date, path) in latest) {
            out[date] = old?.takeIf { seen[date.toString()] == path }?.let { day(it, date) }
                ?: parsePicture(decode(http(API + path)))
                ?: error("schedule grid not found")
        }
        prefs.volynPictures = latest.mapKeys { it.key.toString() }
        return out
    }

    private fun fromSite(today: LocalDate): Map<LocalDate, Map<String, BooleanArray>> {
        val cookies = mutableListOf<String>()
        http(SITE, ua = BROWSER_UA, cookies = cookies)
        val out = mutableMapOf<LocalDate, Map<String, BooleanArray>>()
        for (date in listOf(today, today.plusDays(1))) {
            val form = "formGpvDate=$date&formCity=${URLEncoder.encode("а", "UTF-8")}&formStreet=&searchForm=searchFromForm"
            val html = String(http(SITE + "pagephp.php", ua = BROWSER_UA, cookies = cookies, post = form), Charsets.UTF_8)
            val parsed = parseSite(html)
            if (parsed.isEmpty() && !html.contains("не знайдено")) error("unexpected page")
            parsed[date]?.let { out[date] = it }
        }
        return out
    }

    /** [fresh] plus the cached days from [today] on that it lacks. */
    fun keep(old: RegionData?, fresh: Map<LocalDate, Map<String, BooleanArray>>, today: LocalDate): Map<LocalDate, Map<String, BooleanArray>> {
        old ?: return fresh
        val dates = old.groups.values.flatten().map { it.date }.filter { it >= today && it !in fresh }.toSet()
        return fresh + dates.mapNotNull { d -> day(old, d)?.let { d to it } }
    }

    private fun day(r: RegionData, date: LocalDate): Map<String, BooleanArray>? =
        GROUPS.associateWith { g -> r.days(g).firstOrNull { it.date == date }?.off ?: return null }

    /** Latest picture per date (today and tomorrow) from the archive list, newest id wins. */
    fun parseArchive(today: LocalDate, pages: List<String>): Map<LocalDate, String> {
        val best = mutableMapOf<LocalDate, Pair<Long, String>>()
        for (arr in pages.map { JSONArray(it) }) for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val date = runCatching { LocalDate.parse(o.getString("dateGraph").take(10)) }.getOrNull() ?: continue
            if (date < today || date > today.plusDays(1)) continue
            val path = o.optJSONObject("imageUrl")?.optString("contentUrl").orEmpty()
            if (!path.startsWith("/")) continue
            val id = o.optLong("id")
            if ((best[date]?.first ?: Long.MIN_VALUE) < id) best[date] = id to path
        }
        return best.mapValues { it.value.second }
    }

    private fun decode(bytes: ByteArray): Bitmap? = BitmapFactory.decodeByteArray(bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inScaled = false; inPreferredConfig = Bitmap.Config.ARGB_8888 })

    /**
     * Reads the 6×2 subqueue × 48 half-hour grid by colour. The grid is located from the picture
     * itself (24 equal cells in a row, 24 rows of equal height in two blocks), not from fixed coordinates.
     */
    fun parsePicture(bmp: Bitmap?): Map<String, BooleanArray>? {
        bmp ?: return null
        val w = bmp.width
        val h = bmp.height
        val line = IntArray(maxOf(w, h))
        var cols: IntArray? = null
        var cellW = 0
        for (y in 0 until h) {
            bmp.getPixels(line, 0, w, 0, y, w, 1)
            val r = runs(line, w, 8)
            if (r.size < 24) continue
            val last = r.subList(r.size - 24, r.size)
            val m = last.map { it.last - it.first }.sorted()[12]
            val even = last.all { kotlin.math.abs((it.last - it.first) - m) <= m * 0.15 }
            val tight = (0 until 23).all { last[it + 1].first - last[it].last <= m * 0.3 }
            if (even && tight) {
                cols = IntArray(24) { (last[it].first + last[it].last) / 2 }
                cellW = m
                break
            }
        }
        cols ?: return null
        for (y in 0 until h) line[y] = bmp[cols[0], y]
        var bands = runs(line, h, (cellW * 0.6).toInt())
        if (bands.isEmpty()) return null
        val hm = bands.map { it.last - it.first }.sorted()[bands.size / 2]
        bands = bands.filter { kotlin.math.abs((it.last - it.first) - hm) <= hm * 0.15 }
        if (bands.size != 24) return null
        val out = GROUPS.associateWith { BooleanArray(SLOTS) }
        for ((i, band) in bands.withIndex()) {
            val half = i / 12
            val off = out.getValue(GROUPS[i % 12])
            val y = (band.first + band.last) / 2
            for ((k, x) in cols.withIndex()) {
                off[half * 24 + k] = when (kind(bmp[x, y])) {
                    1 -> false
                    2 -> true
                    else -> return null
                }
            }
        }
        return out
    }

    private fun kind(c: Int): Int {
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        fun near(rr: Int, gg: Int, bb: Int) = (r - rr) * (r - rr) + (g - gg) * (g - gg) + (b - bb) * (b - bb) <= 40 * 40
        return when {
            near(0xB9, 0xC8, 0xD7) -> 1
            near(0x44, 0x6E, 0x9B) -> 2
            else -> 0
        }
    }

    /** Runs of grid-coloured pixels at least [min] long, as first..endExclusive. */
    private fun runs(px: IntArray, n: Int, min: Int): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var s = -1
        for (i in 0..n) {
            val c = i < n && kind(px[i]) != 0
            if (c && s < 0) s = i
            if (!c && s >= 0) { if (i - s >= min) out += s..i; s = -1 }
        }
        return out
    }

    private val siteRow = Regex(
        """<td[^>]*>\s*(\d+\.\d+)\s*</td>\s*<td[^>]*>\s*(\d{4}-\d{2}-\d{2})\s*</td>\s*<td[^>]*>(.*?)</td>""",
        RegexOption.DOT_MATCHES_ALL,
    )
    private val span = Regex("""(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})""")

    /** Address table rows grouped by date and subqueue; subqueues missing on a listed date have no outages. */
    fun parseSite(html: String): Map<LocalDate, Map<String, BooleanArray>> {
        val out = mutableMapOf<LocalDate, MutableMap<String, BooleanArray>>()
        for (m in siteRow.findAll(html)) {
            val (group, d, hours) = m.destructured
            val date = runCatching { LocalDate.parse(d) }.getOrNull() ?: continue
            val day = out.getOrPut(date) { GROUPS.associateWith { BooleanArray(SLOTS) }.toMutableMap() }
            val off = day.getOrPut(group) { BooleanArray(SLOTS) }
            for (s in span.findAll(hours)) {
                val (h1, m1, h2, m2) = s.destructured.toList().map { it.toInt() }
                val from = ((h1 * 60 + m1) / 30).coerceIn(0, SLOTS)
                val to = ((h2 * 60 + m2 + 29) / 30).coerceIn(0, SLOTS)
                for (i in from until to) off[i] = true
            }
        }
        return out
    }

    fun region(days: Map<LocalDate, Map<String, BooleanArray>>): RegionData {
        val groups = (GROUPS + days.values.flatMap { it.keys }).distinct().associateWith { g ->
            days.toSortedMap().map { (d, m) -> DaySlots(d, m[g] ?: BooleanArray(SLOTS)) }
        }
        return RegionData(ID, "Волинська область", "Volyn Oblast", false, groups)
    }

    /** Same shape as the main feed, so [Parser] reads the cache back. */
    fun toJson(r: RegionData): String {
        val sched = JSONObject()
        for (g in r.sortedGroups) {
            val byDate = JSONObject()
            for (d in r.days(g)) {
                val slots = JSONObject()
                for (i in 0 until SLOTS) slots.put(Logic.hm(Logic.slotStart(d.date, i), d.date), if (d.off[i]) 2 else 1)
                byDate.put(d.date.toString(), slots)
            }
            sched.put(g, byDate)
        }
        val region = JSONObject().put("cpu", r.id).put("name_ua", r.nameUk).put("name_en", r.nameEn)
            .put("emergency", r.emergency).put("schedule", sched)
        return JSONObject().put("regions", JSONArray().put(region)).toString()
    }

    private fun http(url: String, ua: String = "svitlograf-android", accept: String? = null,
                     cookies: MutableList<String>? = null, post: String? = null): ByteArray {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.setRequestProperty("User-Agent", ua)
            accept?.let { conn.setRequestProperty("Accept", it) }
            if (!cookies.isNullOrEmpty()) conn.setRequestProperty("Cookie", cookies.joinToString("; "))
            if (post != null) {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                conn.setRequestProperty("Referer", SITE)
                conn.outputStream.use { it.write(post.toByteArray()) }
            }
            if (conn.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${conn.responseCode}")
            cookies?.let { jar ->
                conn.headerFields.filterKeys { it.equals("Set-Cookie", true) }.values.flatten()
                    .map { it.substringBefore(';') }
                    .forEach { c -> jar.removeAll { it.substringBefore('=') == c.substringBefore('=') }; jar += c }
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}
