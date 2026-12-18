package app.svitlograf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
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
        val old = load(ctx)
        val days = runCatching { fromPictures(prefs, old, today) }.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: if (now - prefs.volynSiteAt >= SITE_EVERY_MS) {
                prefs.volynSiteAt = now
                runCatching { fromSite(today) }.getOrNull()
            } else null
        days ?: return false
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
        val runStarts = IntArray(maxOf(w, h) / 4 + 4)
        val runEnds = IntArray(runStarts.size)
        val widths = IntArray(24)

        fun scanRowForCols(y: Int): Pair<IntArray, Int>? {
            bmp.getPixels(line, 0, w, 0, y, w, 1)
            val count = findRuns(line, w, 8, runStarts, runEnds)
            if (count < 24) return null
            val off = count - 24
            for (k in 0 until 24) widths[k] = runEnds[off + k] - runStarts[off + k]
            widths.sort()
            val m = widths[12]
            val maxDiff = m * 0.15
            val maxGap = m * 0.3
            for (k in 0 until 24) {
                val cw = runEnds[off + k] - runStarts[off + k]
                if (kotlin.math.abs(cw - m) > maxDiff) return null
                if (k < 23 && runStarts[off + k + 1] - runEnds[off + k] > maxGap) return null
            }
            return IntArray(24) { (runStarts[off + it] + runEnds[off + it]) / 2 } to m
        }

        var cols: IntArray? = null
        var cellW = 0
        // Coarse stride first: a 24-row grid's cells are tall enough to hit on every 8th row.
        var y = 0
        while (y < h) {
            val found = scanRowForCols(y)
            if (found != null) { cols = found.first; cellW = found.second; break }
            y += 8
        }
        if (cols == null) {
            for (yy in 0 until h) {
                if (yy % 8 == 0) continue
                val found = scanRowForCols(yy)
                if (found != null) { cols = found.first; cellW = found.second; break }
            }
        }
        cols ?: return null

        bmp.getPixels(line, 0, 1, cols[0], 0, 1, h)
        val bandCount = findRuns(line, h, (cellW * 0.6).toInt(), runStarts, runEnds)
        if (bandCount == 0) return null
        val bandHeights = IntArray(bandCount) { runEnds[it] - runStarts[it] }
        bandHeights.sort()
        val hm = bandHeights[bandCount / 2]
        val maxHDiff = hm * 0.15
        val bandYs = IntArray(24)
        var kept = 0
        for (i in 0 until bandCount) {
            val bh = runEnds[i] - runStarts[i]
            if (kotlin.math.abs(bh - hm) <= maxHDiff) {
                if (kept == 24) return null
                bandYs[kept++] = (runStarts[i] + runEnds[i]) / 2
            }
        }
        if (kept != 24) return null

        val out = LinkedHashMap<String, BooleanArray>(16)
        for (g in GROUPS) out[g] = BooleanArray(SLOTS)
        val groupArrs = Array(12) { out.getValue(GROUPS[it]) }
        for (i in 0 until 24) {
            val half = i / 12
            val off = groupArrs[i % 12]
            bmp.getPixels(line, 0, w, 0, bandYs[i], w, 1)
            val base = half * 24
            for (k in 0 until 24) {
                off[base + k] = when (kind(line[cols[k]])) {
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
        val dr1 = r - 0xB9; val dg1 = g - 0xC8; val db1 = b - 0xD7
        if (dr1 * dr1 + dg1 * dg1 + db1 * db1 <= 1600) return 1
        val dr2 = r - 0x44; val dg2 = g - 0x6E; val db2 = b - 0x9B
        if (dr2 * dr2 + dg2 * dg2 + db2 * db2 <= 1600) return 2
        return 0
    }

    /** Runs of grid-coloured pixels at least [min] long written into [starts]/[ends]; returns count. */
    private fun findRuns(px: IntArray, n: Int, min: Int, starts: IntArray, ends: IntArray): Int {
        var count = 0
        var s = -1
        for (i in 0 until n) {
            val c = kind(px[i]) != 0
            if (c) {
                if (s < 0) s = i
            } else if (s >= 0) {
                if (i - s >= min && count < starts.size) { starts[count] = s; ends[count] = i; count++ }
                s = -1
            }
        }
        if (s >= 0 && n - s >= min && count < starts.size) { starts[count] = s; ends[count] = n; count++ }
        return count
    }

    private class SiteDateState(
        val map: LinkedHashMap<String, BooleanArray>,
        val arrs: Array<BooleanArray>,
        val lastHours: Array<String?> = arrayOfNulls(12),
        var extraSeen: HashSet<String>? = null,
    )

    /** Address table rows grouped by date and subqueue; subqueues missing on a listed date have no outages. */
    fun parseSite(html: String): Map<LocalDate, Map<String, BooleanArray>> {
        val out = LinkedHashMap<LocalDate, MutableMap<String, BooleanArray>>()
        val states = HashMap<LocalDate, SiteDateState>(4)
        val len = html.length
        var pos = 0
        var lastDateStr = ""
        var lastDate: LocalDate? = null
        var lastState: SiteDateState? = null

        while (pos < len) {
            val td1 = html.indexOf("<td", pos)
            if (td1 < 0) break
            val gt1 = html.indexOf('>', td1 + 3)
            if (gt1 < 0) break
            val end1 = html.indexOf("</td>", gt1 + 1)
            if (end1 < 0) break

            // Trim first cell and check if it looks like "N.M" (subqueue).
            var gStart = gt1 + 1
            var gEnd = end1
            while (gStart < gEnd && html[gStart] <= ' ') gStart++
            while (gEnd > gStart && html[gEnd - 1] <= ' ') gEnd--
            val gIdx = groupIndex(html, gStart, gEnd)
            if (gIdx < 0 && !isGroup(html, gStart, gEnd)) {
                pos = end1 + 5
                continue
            }

            // Second cell must immediately follow whitespace after </td>.
            var p2 = end1 + 5
            while (p2 < len && html[p2] <= ' ') p2++
            if (p2 + 2 >= len || html[p2] != '<' || html[p2 + 1] != 't' || html[p2 + 2] != 'd') { pos = p2; continue }
            val gt2 = html.indexOf('>', p2 + 3)
            if (gt2 < 0) break
            val end2 = html.indexOf("</td>", gt2 + 1)
            if (end2 < 0) break

            var dStart = gt2 + 1
            var dEnd = end2
            while (dStart < dEnd && html[dStart] <= ' ') dStart++
            while (dEnd > dStart && html[dEnd - 1] <= ' ') dEnd--
            if (dEnd - dStart != 10 || html[dStart + 4] != '-' || html[dStart + 7] != '-') {
                pos = p2
                continue
            }

            // Third cell (hours).
            var p3 = end2 + 5
            while (p3 < len && html[p3] <= ' ') p3++
            if (p3 + 2 >= len || html[p3] != '<' || html[p3 + 1] != 't' || html[p3 + 2] != 'd') { pos = p3; continue }
            val gt3 = html.indexOf('>', p3 + 3)
            if (gt3 < 0) break
            val end3 = html.indexOf("</td>", gt3 + 1)
            if (end3 < 0) break

            pos = end3 + 5
            val ds: SiteDateState
            if (lastDateStr.length == 10 && html.regionMatches(dStart, lastDateStr, 0, 10)) {
                ds = lastState ?: continue
            } else {
                val dateStr = html.substring(dStart, dEnd)
                lastDateStr = dateStr
                val date = Parser.parseIsoDateFast(dateStr)
                lastDate = date
                if (date == null) { lastState = null; continue }
                ds = states.getOrPut(date) {
                    val map = LinkedHashMap<String, BooleanArray>(16)
                    val arrs = Array(12) { idx -> BooleanArray(SLOTS).also { map[GROUPS[idx]] = it } }
                    out[date] = map
                    SiteDateState(map, arrs)
                }
                lastState = ds
            }

            val hStart = gt3 + 1
            val hLen = end3 - hStart
            if (gIdx >= 0) {
                val prev = ds.lastHours[gIdx]
                if (prev != null) {
                    if (prev.length == hLen && html.regionMatches(hStart, prev, 0, hLen)) continue
                    val hours = html.substring(hStart, end3)
                    val extra = ds.extraSeen ?: HashSet<String>(16).also { ds.extraSeen = it }
                    if (!extra.add("${GROUPS[gIdx]}|$hours")) continue
                } else {
                    ds.lastHours[gIdx] = html.substring(hStart, end3)
                }
                parseSpans(html, hStart, end3, ds.arrs[gIdx])
            } else {
                val group = html.substring(gStart, gEnd)
                val hours = html.substring(hStart, end3)
                val extra = ds.extraSeen ?: HashSet<String>(16).also { ds.extraSeen = it }
                if (!extra.add("$group|$hours")) continue
                val off = ds.map.getOrPut(group) { BooleanArray(SLOTS) }
                parseSpans(html, hStart, end3, off)
            }
        }
        return out
    }

    private fun groupIndex(s: String, start: Int, end: Int): Int {
        if (end - start != 3 || s[start + 1] != '.') return -1
        val q = s[start] - '1'
        val sub = s[start + 2] - '1'
        return if (q in 0..5 && sub in 0..1) q * 2 + sub else -1
    }

    private fun isGroup(s: String, start: Int, end: Int): Boolean {
        if (end - start < 3 || s[start] !in '0'..'9') return false
        var dot = -1
        for (i in start until end) {
            val c = s[i]
            if (c == '.') {
                if (dot >= 0 || i == start || i == end - 1) return false
                dot = i
            } else if (c !in '0'..'9') {
                return false
            }
        }
        return dot > 0
    }

    private fun parseSpans(s: String, start: Int, end: Int, off: BooleanArray) {
        var i = start
        while (i < end) {
            if (s[i] !in '0'..'9') { i++; continue }
            val h1Start = i
            while (i < end && s[i] in '0'..'9' && i - h1Start < 2) i++
            if (i >= end || s[i] != ':' || i + 2 >= end) continue
            val h1 = parseInt2(s, h1Start, i)
            val m1 = parseInt2(s, i + 1, i + 3)
            if (m1 < 0) continue
            var j = i + 3
            while (j < end && s[j] <= ' ') j++
            if (j >= end || s[j] != '-') { i = j; continue }
            j++
            while (j < end && s[j] <= ' ') j++
            val h2Start = j
            while (j < end && s[j] in '0'..'9' && j - h2Start < 2) j++
            if (j == h2Start || j >= end || s[j] != ':' || j + 2 >= end) { i = j; continue }
            val h2 = parseInt2(s, h2Start, j)
            val m2 = parseInt2(s, j + 1, j + 3)
            if (m2 < 0) { i = j; continue }
            val from = ((h1 * 60 + m1) / 30).coerceIn(0, SLOTS)
            val to = ((h2 * 60 + m2 + 29) / 30).coerceIn(0, SLOTS)
            for (k in from until to) off[k] = true
            i = j + 3
        }
    }

    private fun parseInt2(s: String, start: Int, end: Int): Int {
        var v = 0
        for (i in start until end) {
            val d = s[i] - '0'
            if (d !in 0..9) return -1
            v = v * 10 + d
        }
        return v
    }

    fun region(days: Map<LocalDate, Map<String, BooleanArray>>): RegionData {
        val groups = (GROUPS + days.values.flatMap { it.keys }).distinct().associateWith { g ->
            days.toSortedMap().map { (d, m) -> DaySlots(d, m[g] ?: BooleanArray(SLOTS)) }
        }
        return RegionData(ID, "Волинська область", "Volyn Oblast", false, groups)
    }

    /** Same shape as the main feed, so [Parser] reads the cache back. */
    fun toJson(r: RegionData): String {
        val sb = StringBuilder(16_384)
        sb.append("{\"regions\":[{\"cpu\":").append(JSONObject.quote(r.id))
            .append(",\"name_ua\":").append(JSONObject.quote(r.nameUk))
            .append(",\"name_en\":").append(JSONObject.quote(r.nameEn))
            .append(",\"emergency\":").append(r.emergency)
            .append(",\"schedule\":{")
        val gs = r.sortedGroups
        for (gi in gs.indices) {
            if (gi > 0) sb.append(',')
            val g = gs[gi]
            sb.append('"').append(g).append("\":{")
            val days = r.days(g)
            for (di in days.indices) {
                if (di > 0) sb.append(',')
                val d = days[di]
                val off = d.off
                sb.append('"').append(d.date).append("\":{")
                for (i in 0 until SLOTS) {
                    if (i > 0) sb.append(',')
                    sb.append('"').append(SLOT_HM[i]).append("\":").append(if (off[i]) '2' else '1')
                }
                sb.append('}')
            }
            sb.append('}')
        }
        sb.append("}}]}")
        return sb.toString()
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
