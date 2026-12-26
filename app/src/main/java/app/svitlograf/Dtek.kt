package app.svitlograf

import app.svitlograf.Diagnostics.Code as Outcome
import app.svitlograf.Diagnostics.Stage as Step

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Emergency outages for one exact address, read by the phone itself from DTEK's "check your address" page.
 * Flow: GET /ua/shutdowns (csrf meta + cookies + street list), then POST /ua/ajax method=getHomeNum per street.
 * dtek-oem answers plain HTTP; krem/dnem/kem sit behind an Imperva JS challenge, so a hidden WebView passes it first.
 */
object Dtek {
    enum class Site(val key: String, val host: String, val regions: Set<String>, val hasCity: Boolean, val label: Int) {
        OEM("oem", "www.dtek-oem.com.ua", setOf("odeska-oblast"), true, R.string.dtek_oem),
        KREM("krem", "www.dtek-krem.com.ua", setOf("kiivska-oblast", "kyivska-oblast"), true, R.string.dtek_krem),
        DNEM("dnem", "www.dtek-dnem.com.ua", setOf("dnipropetrovska-oblast", "dnipro-dnem"), true, R.string.dtek_dnem),
        KEM("kem", "www.dtek-kem.com.ua", setOf("kyiv"), false, R.string.dtek_kem);

        val page get() = "https://$host/ua/shutdowns"
        val ajax get() = "https://$host/ua/ajax"

        companion object {
            fun of(region: String?): Site? = entries.firstOrNull { region != null && region in it.regions }
            fun byKey(key: String?): Site? = entries.firstOrNull { it.key == key }
        }
    }

    data class Address(val site: String, val city: String?, val street: String, val house: String, val consented: Boolean = false) {
        fun label(): String = listOfNotNull(city, street, house).joinToString(", ")

        fun toJson(): JSONObject = JSONObject().put("site", site).put("city", city ?: JSONObject.NULL)
            .put("street", street).put("house", house).put("consented", consented)

        companion object {
            fun fromJson(o: JSONObject): Address? = runCatching {
                Address(o.getString("site"), if (o.isNull("city")) null else o.getString("city"), o.getString("street"), o.getString("house"),
                    o.opt("consented") == true)
            }.getOrNull()
        }
    }

    /** One house's entry from getHomeNum. [reason] is DTEK's sub_type, empty when there is no outage. */
    class House(val reason: String, val start: LocalDateTime?, val end: LocalDateTime?, val groups: List<String>) {
        val hasOutage: Boolean get() = reason.isNotBlank()

        /** Outages by the hourly schedule are already in the schedule: only the rest overrides it. */
        val unplanned: Boolean get() = hasOutage && !reason.contains("Стабілізац", true) && !reason.contains("графіку", true)
        val emergency: Boolean get() = reason.contains("Аварій", true)

        fun toJson(): JSONObject = JSONObject().put("reason", reason)
            .put("start", start?.toString() ?: JSONObject.NULL).put("end", end?.toString() ?: JSONObject.NULL)
            .put("groups", JSONArray(groups))

        companion object {
            fun fromJson(o: JSONObject?): House? = o?.let {
                House(
                    it.optString("reason"),
                    it.optString("start").takeIf { s -> s.isNotEmpty() && !it.isNull("start") }?.let(LocalDateTime::parse),
                    it.optString("end").takeIf { s -> s.isNotEmpty() && !it.isNull("end") }?.let(LocalDateTime::parse),
                    it.optJSONArray("groups")?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty(),
                )
            }
        }
    }

    /** Stored per address (place id) after each check; [via] and [debug] are shown in debug builds. */
    class State(
        val checkedAt: Long,
        val house: House?,
        val updated: String?,
        val via: String?,
        val debug: String?,
        val error: String?,
    ) {
        fun toJson(): String = JSONObject().put("checkedAt", checkedAt)
            .put("house", house?.toJson() ?: JSONObject.NULL)
            .put("updated", updated ?: JSONObject.NULL).put("via", via ?: JSONObject.NULL)
            .put("debug", debug ?: JSONObject.NULL).put("error", error ?: JSONObject.NULL).toString()

        companion object {
            fun fromJson(raw: String?): State? = runCatching {
                val o = JSONObject(raw ?: return null)
                fun str(k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
                State(o.optLong("checkedAt"), House.fromJson(o.optJSONObject("house")), str("updated"), str("via"), str("debug"), str("error"))
            }.getOrNull()
        }
    }

    class Challenge : Exception("imperva_challenge")
    class Expired : Exception("session_expired")

    /** csrf token + cookies that worked for plain HTTP on a site. */
    private class Session(val csrf: String, val cookies: Map<String, String>, val ua: String, val source: String) {
        fun toJson(): String = JSONObject().put("csrf", csrf).put("cookies", JSONObject(cookies as Map<*, *>)).put("ua", ua).put("source", source).toString()

        companion object {
            fun fromJson(raw: String?): Session? = runCatching {
                val o = JSONObject(raw ?: return null)
                val c = o.getJSONObject("cookies")
                Session(o.getString("csrf"), c.keys().asSequence().associateWith { c.getString(it) }, o.getString("ua"), o.getString("source"))
            }.getOrNull()
        }
    }

    /** A fresh state older than this no longer overrides the schedule. */
    const val FRESH_MS = 3 * 60 * 60_000L
    private const val EVERY_MS = 29 * 60_000L
    private const val EVERY_ACTIVE_MS = 14 * 60_000L
    private const val STREETS_MAX_AGE_MS = 7 * 24 * 60 * 60_000L
    private const val UA = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private val dtekTime = DateTimeFormatter.ofPattern("HH:mm dd.MM.yyyy", Locale.US)
    private val updateFactFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm", Locale.US)
    private val csrfRe = Regex("""<meta\s+name="csrf-token"\s+content="([^"]+)"""")

    // --- parsing ---

    fun parseTime(s: String?): LocalDateTime? = s?.trim()?.takeIf { it.isNotEmpty() }?.let { runCatching { LocalDateTime.parse(it, dtekTime) }.getOrNull() }

    fun group(reason: String): String? {
        val len = reason.length
        var i = reason.indexOf("GPV")
        while (i >= 0) {
            var p = i + 3
            val d1Start = p
            while (p < len && reason[p] in '0'..'9') p++
            if (p > d1Start && p < len && reason[p] == '.') {
                p++
                val d2Start = p
                while (p < len && reason[p] in '0'..'9') p++
                if (p > d2Start) return reason.substring(d1Start, p)
            }
            i = reason.indexOf("GPV", i + 3)
        }
        return null
    }

    /** getHomeNum's "data": house number → its entry. */
    fun parseHouses(json: JSONObject): Map<String, House> {
        val data = json.optJSONObject("data") ?: return emptyMap()
        return data.keys().asSequence().associateWith { k ->
            val o = data.optJSONObject(k) ?: JSONObject()
            House(
                o.optString("sub_type").takeUnless { o.isNull("sub_type") }.orEmpty().trim(),
                parseTime(o.optString("start_date").takeUnless { o.isNull("start_date") }),
                parseTime(o.optString("end_date").takeUnless { o.isNull("end_date") }),
                o.optJSONArray("sub_type_reason")?.let { a -> (0 until a.length()).mapNotNull { group(a.optString(it)) } }.orEmpty(),
            )
        }
    }

    /** The page's DisconSchedule.streets: city → streets, or "" → streets for Kyiv (no city field). */
    fun parseStreets(html: String): Map<String, List<String>>? {
        val at = html.indexOf("DisconSchedule.streets")
        if (at < 0) return null
        val eq = html.indexOf('=', at)
        if (eq < 0) return null
        return runCatching { streetsFrom(JSONTokener(html.substring(eq + 1)).nextValue()) }.getOrNull()
    }

    fun streetsFrom(v: Any?): Map<String, List<String>>? = when (v) {
        is JSONObject -> v.keys().asSequence().associateWith { k -> v.optJSONArray(k)?.let { a -> (0 until a.length()).map(a::getString) }.orEmpty() }
        is JSONArray -> mapOf("" to (0 until v.length()).map(v::getString))
        else -> null
    }

    /** Lowercase, apostrophes dropped, ґ/ї folded, for matching what people type. */
    fun norm(s: String): String {
        val len = s.length
        val sb = StringBuilder(len)
        var pendingSpace = false
        for (i in 0 until len) {
            val raw = s[i]
            if (raw == '\'' || raw == '\u2019' || raw == '\u02BC' || raw == '`') continue
            if (raw == '.' || raw.isWhitespace()) {
                if (sb.isNotEmpty()) pendingSpace = true
                continue
            }
            if (pendingSpace) { sb.append(' '); pendingSpace = false }
            val c = raw.lowercaseChar()
            sb.append(
                when (c) {
                    'ґ' -> 'г'
                    'ё' -> 'е'
                    'ї' -> 'і'
                    else -> c
                },
            )
        }
        return sb.toString()
    }

    private val streetTypes = setOf("вул", "просп", "пров", "пл", "бульв", "б-р", "туп", "узв", "шосе", "наб", "проїзд", "майд", "м", "с", "смт", "с-ще", "сщ", "мкр", "кв-л", "дор", "лінія", "алея", "в зд", "проспект", "вулиця", "провулок")

    internal fun queryTokens(query: String): List<String> {
        val n = norm(query)
        if (n.isEmpty()) return emptyList()
        val out = ArrayList<String>(4)
        var i = 0
        val len = n.length
        while (i < len) {
            val sp = n.indexOf(' ', i).let { if (it < 0) len else it }
            if (sp > i) {
                val tok = n.substring(i, sp)
                if (tok !in streetTypes) out.add(tok)
            }
            i = sp + 1
        }
        return out
    }

    internal fun matchesNorm(normName: String, tokens: List<String>): Boolean {
        if (tokens.isEmpty()) return true
        val nLen = normName.length
        for (ti in tokens.indices) {
            val t = tokens[ti]
            val tLen = t.length
            var found = false
            var i = 0
            while (i <= nLen - tLen) {
                if (normName.regionMatches(i, t, 0, tLen)) { found = true; break }
                val sp = normName.indexOf(' ', i)
                if (sp < 0) break
                i = sp + 1
            }
            if (!found) return false
        }
        return true
    }

    internal fun coreWord(normName: String): String {
        val len = normName.length
        var i = 0
        while (i < len) {
            val sp = normName.indexOf(' ', i).let { if (it < 0) len else it }
            if (sp > i) {
                val w = normName.substring(i, sp)
                if (w !in streetTypes) return w
            }
            i = sp + 1
        }
        return ""
    }

    /**
     * Every typed word must start a word of the name; the street type ("вул.", "просп.") is optional.
     * "князя" finds "просп. Князя Володимира Великого"; "кн вол" too.
     */
    fun matches(name: String, query: String): Boolean {
        val q = queryTokens(query)
        return q.isEmpty() || matchesNorm(norm(name), q)
    }

    internal class SearchEntry(val name: String, val norm: String, val core: String)

    internal fun indexNames(names: List<String>): List<SearchEntry> = ArrayList<SearchEntry>(names.size).apply {
        for (i in names.indices) {
            val name = names[i]
            val n = norm(name)
            add(SearchEntry(name, n, coreWord(n)))
        }
    }

    internal fun searchIndexed(entries: List<SearchEntry>, query: String, limit: Int = 50): List<String> {
        val q = queryTokens(query)
        val q0 = q.firstOrNull()
        val primary = ArrayList<SearchEntry>()
        val secondary = ArrayList<SearchEntry>()
        for (i in entries.indices) {
            val e = entries[i]
            if (!matchesNorm(e.norm, q)) continue
            if (q0 != null && e.core.startsWith(q0)) primary.add(e) else secondary.add(e)
        }
        val cmp = Comparator<SearchEntry> { a, b -> a.norm.compareTo(b.norm) }
        primary.sortWith(cmp)
        val out = ArrayList<String>(minOf(limit, primary.size + secondary.size))
        for (i in 0 until minOf(limit, primary.size)) out.add(primary[i].name)
        val rem = limit - out.size
        if (rem > 0 && secondary.isNotEmpty()) {
            secondary.sortWith(cmp)
            for (i in 0 until minOf(rem, secondary.size)) out.add(secondary[i].name)
        }
        return out
    }

    /** Best matches first: names whose first meaningful word starts with the query, then the rest, alphabetically. */
    fun search(names: Collection<String>, query: String, limit: Int = 50): List<String> {
        val q = queryTokens(query)
        val q0 = q.firstOrNull()
        val primary = ArrayList<Pair<String, String>>()
        val secondary = ArrayList<Pair<String, String>>()
        for (name in names) {
            val n = norm(name)
            if (!matchesNorm(n, q)) continue
            if (q0 != null && coreWord(n).startsWith(q0)) primary.add(name to n) else secondary.add(name to n)
        }
        val cmp = Comparator<Pair<String, String>> { a, b -> a.second.compareTo(b.second) }
        primary.sortWith(cmp)
        val out = ArrayList<String>(minOf(limit, primary.size + secondary.size))
        for (i in 0 until minOf(limit, primary.size)) out.add(primary[i].first)
        val rem = limit - out.size
        if (rem > 0 && secondary.isNotEmpty()) {
            secondary.sortWith(cmp)
            for (i in 0 until minOf(rem, secondary.size)) out.add(secondary[i].first)
        }
        return out
    }

    private fun leadingHouseNum(s: String): Int {
        val len = s.length
        if (len == 0 || s[0] !in '0'..'9') return Int.MAX_VALUE
        var v = 0L
        var i = 0
        while (i < len) {
            val d = s[i] - '0'
            if (d !in 0..9) break
            v = v * 10L + d
            if (v > Int.MAX_VALUE) return Int.MAX_VALUE
            i++
        }
        return v.toInt()
    }

    /** House numbers in natural order: 2, 2/1, 2А, 10, 118. */
    fun sortHouses(hs: Collection<String>): List<String> {
        val list = ArrayList<Pair<Int, String>>(hs.size)
        for (h in hs) list.add(leadingHouseNum(h) to h)
        list.sortWith { a, b ->
            val c = a.first.compareTo(b.first)
            if (c != 0) c else a.second.compareTo(b.second)
        }
        return ArrayList<String>(list.size).apply { for (p in list) add(p.second) }
    }

    // --- storage ---

    private fun sp(ctx: Context) = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)

    private val stateCache = java.util.concurrent.ConcurrentHashMap<Int, Pair<String, State?>>()

    fun state(ctx: Context, placeId: Int): State? {
        val raw = sp(ctx).getString("dtek_$placeId", null) ?: return null
        val cached = stateCache[placeId]
        if (cached != null && (cached.first === raw || cached.first == raw)) return cached.second
        return State.fromJson(raw).also { stateCache[placeId] = raw to it }
    }

    private fun saveState(ctx: Context, placeId: Int, s: State) {
        val json = s.toJson()
        stateCache[placeId] = json to s
        sp(ctx).edit { putString("dtek_$placeId", json) }
    }

    /** Stores what the address picker just read, so the address shows its outage without another request. */
    fun save(ctx: Context, placeId: Int, house: House, street: Street?) =
        saveState(ctx, placeId, State(System.currentTimeMillis(), house, street?.updated, street?.via, street?.debug, null))

    internal fun forgetCached(placeId: Int) { stateCache.remove(placeId) }

    fun clear(ctx: Context, placeId: Int) {
        stateCache.remove(placeId)
        sp(ctx).edit { remove("dtek_$placeId") }
    }

    private fun session(ctx: Context, site: Site) = Session.fromJson(sp(ctx).getString("dtek_s_${site.key}", null))
    private fun saveSession(ctx: Context, site: Site, s: Session?) = sp(ctx).edit { if (s == null) remove("dtek_s_${site.key}") else putString("dtek_s_${site.key}", s.toJson()) }

    private fun streetsFile(ctx: Context, site: Site) = File(ctx.filesDir, "dtek_streets_${site.key}.json")

    private class StreetsCache(val stamp: Long, val data: Map<String, List<String>>)
    private val streetsCache = java.util.concurrent.ConcurrentHashMap<Site, StreetsCache>()

    private fun hasFreshStreets(ctx: Context, site: Site): Boolean {
        val f = streetsFile(ctx, site)
        return f.exists() && f.length() > 2 && System.currentTimeMillis() - f.lastModified() <= STREETS_MAX_AGE_MS
    }

    fun cachedStreets(ctx: Context, site: Site): Map<String, List<String>>? = runCatching {
        val f = streetsFile(ctx, site)
        if (!f.exists() || System.currentTimeMillis() - f.lastModified() > STREETS_MAX_AGE_MS) return@runCatching null
        val stamp = f.lastModified() xor f.length()
        streetsCache[site]?.takeIf { it.stamp == stamp }?.data
            ?: streetsFrom(JSONTokener(f.readText()).nextValue())?.also { streetsCache[site] = StreetsCache(stamp, it) }
    }.getOrNull()

    private fun saveStreets(ctx: Context, site: Site, raw: String) = runCatching { streetsFile(ctx, site).writeText(raw) }

    private fun saveStreets(ctx: Context, site: Site, m: Map<String, List<String>>) =
        saveStreets(ctx, site, JSONObject().apply { m.forEach { (k, v) -> put(k, JSONArray(v)) } }.toString())

    /** The outage at this address that the schedule doesn't know about, if any (fresh state only). */
    fun active(ctx: Context, place: Place?, nowMs: Long = System.currentTimeMillis()): House? {
        if (place?.address?.consented != true) return null
        val s = state(ctx, place.id) ?: return null
        val age = nowMs - s.checkedAt
        if (s.checkedAt <= 0 || age !in 0 until FRESH_MS) return null
        val h = s.house ?: return null
        if (!h.unplanned) return null
        val now = LocalDateTime.now(KYIV)
        return h.takeIf { it.start == null || !it.start.isAfter(now.plusMinutes(5)) }
    }

    // --- network ---

    private class Resp(val code: Int, val body: String, val cookies: Map<String, String>)

    private fun http(url: String, ua: String, cookies: Map<String, String>, form: String? = null, csrf: String? = null, referer: String? = null): Resp {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", ua)
            setRequestProperty("Accept-Language", "uk-UA,uk;q=0.9")
            if (cookies.isNotEmpty()) setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            if (referer != null) setRequestProperty("Referer", referer)
            if (form != null) {
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("X-Requested-With", "XMLHttpRequest")
                setRequestProperty("Accept", "application/json, text/javascript, */*; q=0.01")
                if (csrf != null) setRequestProperty("X-CSRF-Token", csrf)
            }
        }
        try {
            if (form != null) conn.outputStream.use { it.write(form.toByteArray()) }
            val code = conn.responseCode
            val got = mutableMapOf<String, String>()
            conn.headerFields.forEach { (k, vs) ->
                if (k != null && k.equals("Set-Cookie", true)) vs.forEach { v ->
                    val kv = v.substringBefore(';')
                    val name = kv.substringBefore('=').trim()
                    if (name.isNotEmpty() && '=' in kv) got[name] = kv.substringAfter('=').trim()
                }
            }
            val body = (if (code < 400) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            return Resp(code, body, got)
        } finally {
            conn.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    fun form(site: Site, city: String?, street: String): String {
        val fields = buildList {
            if (site.hasCity && city != null) add("city" to city)
            add("street" to street)
            add("updateFact" to LocalDateTime.now(KYIV).format(updateFactFmt))
        }
        return "method=getHomeNum&" + fields.mapIndexed { i, (n, v) -> "data[$i][name]=${enc(n)}&data[$i][value]=${enc(v)}" }.joinToString("&")
    }

    /** GET the page over plain HTTP; throws [Challenge] when Imperva answers with its JS stub. */
    private fun plainSession(ctx: Context, site: Site): Session {
        val r = http(site.page, UA, emptyMap())
        val csrf = csrfRe.find(r.body)?.groupValues?.get(1) ?: throw Challenge()
        parseStreets(r.body)?.let { saveStreets(ctx, site, it) }
        return Session(csrf, r.cookies, UA, "http")
    }

    private fun post(site: Site, s: Session, city: String?, street: String): JSONObject {
        val r = http(site.ajax, s.ua, s.cookies, form(site, city, street), s.csrf, site.page)
        val body = r.body.trim()
        if (r.code != 200 || !body.startsWith("{")) throw Expired()
        val o = JSONObject(body)
        if (!o.optBoolean("result", false) && o.optString("result") != "true") throw Expired()
        return o
    }

    class Street(val houses: Map<String, House>, val updated: String?, val via: String, val debug: String)

    /**
     * All houses of one street. Tries the saved session, then plain HTTP, then the WebView.
     * Must run off the main thread.
     */
    fun street(ctx: Context, site: Site, city: String?, street: String, allowed: () -> Boolean): Street {
        check(allowed())
        val t0 = System.currentTimeMillis()
        val log = StringBuilder()
        fun done(o: JSONObject, via: String): Street {
            log.append("ok ${System.currentTimeMillis() - t0} ms")
            return Street(parseHouses(o), o.optString("updateTimestamp").ifEmpty { null }, via, log.toString())
        }
        session(ctx, site)?.let { s ->
            try { return done(post(site, s, city, street), "${s.source}, saved session") } catch (e: Exception) {
                log.append("saved session: ${e.message}; ")
                saveSession(ctx, site, null)
            }
        }
        try {
            check(allowed())
            val s = plainSession(ctx, site)
            check(allowed())
            val o = post(site, s, city, street)
            saveSession(ctx, site, s)
            return done(o, "http")
        } catch (e: Challenge) {
            log.append("http: challenge; ")
        } catch (e: Exception) {
            log.append("http: ${e.message}; ")
        }
        val w = web(ctx, site, city, street, needStreets = !hasFreshStreets(ctx, site), allowed = allowed)
        w.streets?.let { saveStreets(ctx, site, it) }
        val json = w.json ?: throw IllegalStateException(log.append("webview: ${w.error}").toString())
        log.append("webview ${w.ms} ms; ")
        // Can plain HTTP go on with the WebView's cookies? Then the next checks skip the WebView.
        if (allowed() && w.csrf != null && w.cookies.isNotEmpty()) {
            val s = Session(w.csrf, w.cookies, w.ua, "webview cookies")
            val reuse = runCatching { post(site, s, city, street) }.isSuccess
            log.append("cookies over http: ${if (reuse) "yes" else "no"}; ")
            if (reuse) saveSession(ctx, site, s)
        }
        return done(JSONObject(json), "webview")
    }

    /** Street list for the address picker: cache, plain HTTP, or the WebView. Off the main thread. */
    fun streets(ctx: Context, site: Site, allowed: () -> Boolean): Map<String, List<String>> {
        cachedStreets(ctx, site)?.let { return it }
        check(allowed())
        runCatching { plainSession(ctx, site).also { saveSession(ctx, site, it) } }
        cachedStreets(ctx, site)?.let { return it }
        val w = web(ctx, site, null, null, needStreets = true, allowed = allowed)
        w.streets?.let { saveStreets(ctx, site, it); return it }
        throw IllegalStateException(w.error ?: "no_streets")
    }

    /** Checks one address and stores the result. Off the main thread. */
    internal fun check(
        ctx: Context, place: Place, trace: Int = 0,
        lookup: (Context, Site, String?, String, () -> Boolean) -> Street = ::street,
    ): State? {
        val a = place.address?.takeIf { it.consented } ?: return null
        fun allowed() = Prefs(ctx).place(place.id)?.address == a
        if (!allowed()) return null
        val site = Site.byKey(a.site) ?: return null
        val now = System.currentTimeMillis()
        val started = Diagnostics.clock()
        var outcome = Outcome.OK
        val st = try {
            val r = lookup(ctx, site, a.city, a.street, ::allowed)
            val h = r.houses[a.house]
            if (h == null) outcome = Outcome.NOT_FOUND
            State(now, h ?: House("", null, null, emptyList()), r.updated, r.via, r.debug, if (h == null) "house_not_found" else null)
        } catch (e: Exception) {
            outcome = Diagnostics.reason(e)
            val old = state(ctx, place.id)
            State(old?.checkedAt ?: 0, old?.house, old?.updated, old?.via, e.message, e.message ?: e.javaClass.simpleName)
        }
        synchronized(Prefs.placeLock) {
            if (!allowed()) return null
            saveState(ctx, place.id, st)
        }
        Diagnostics.event(ctx, Step.DTEK, outcome, trace, started)
        return st
    }

    /** From the periodic sync: every ~30 min, every ~15 min while an outage is on. */
    fun syncAll(ctx: Context, force: Boolean = false, trace: Int = 0) {
        val now = System.currentTimeMillis()
        Prefs(ctx).places.filter { it.address?.consented == true }.forEach { p ->
            val s = state(ctx, p.id)
            val every = if (active(ctx, p, now) != null) EVERY_ACTIVE_MS else EVERY_MS
            val due = s == null || s.error != null && now - s.checkedAt > 5 * 60_000 || now - s.checkedAt >= every
            if (force || due) check(ctx, p, trace)
        }
    }

    @Volatile private var busy = false

    /** When the app opens: re-check addresses not checked in the last 5 min, then redraw. */
    fun onOpen(ctx: Context) {
        val now = System.currentTimeMillis()
        val due = Prefs(ctx).places.filter { it.address?.consented == true && now - (state(ctx, it.id)?.checkedAt ?: 0) > 5 * 60_000 }
        if (due.isEmpty() || busy) return
        busy = true
        Thread {
            try {
                due.forEach { runCatching { check(ctx, it) } }
                Widget.updateAll(ctx)
                Live.refresh(ctx)
            } finally {
                busy = false
            }
        }.start()
    }

    // --- WebView (sites behind the Imperva JS challenge) ---

    class Web(
        val csrf: String?, val cookies: Map<String, String>, val ua: String,
        val streets: Map<String, List<String>>?, val json: String?, val error: String?, val ms: Long,
    )

    private val skip = Regex("""\.(png|jpe?g|gif|svg|webp|ico|woff2?|ttf|css)(\?|$)""", RegexOption.IGNORE_CASE)

    /**
     * Loads the page in a hidden WebView until the csrf meta appears (the challenge reloads the page by itself),
     * then optionally reads the street list and runs getHomeNum from inside the page. Blocks up to [timeoutMs].
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun web(ctx: Context, site: Site, city: String?, street: String?, needStreets: Boolean, allowed: () -> Boolean, timeoutMs: Long = 45_000): Web {
        if (Looper.myLooper() == Looper.getMainLooper()) throw IllegalStateException("web() blocks: call it off the main thread")
        val main = Handler(Looper.getMainLooper())
        val latch = CountDownLatch(1)
        val t0 = System.currentTimeMillis()
        var csrf: String? = null
        var streets: Map<String, List<String>>? = null
        var json: String? = null
        var error: String? = null
        var ua = UA
        var view: WebView? = null
        fun finish(err: String? = null) {
            if (latch.count == 0L) return
            error = err
            latch.countDown()
        }
        main.post {
            try {
                if (!allowed()) return@post finish("cancelled")
                val wv = WebView(ctx.applicationContext)
                view = wv
                ua = WebSettings.getDefaultUserAgent(ctx)
                CookieManager.getInstance().setAcceptCookie(true)
                wv.settings.javaScriptEnabled = true
                wv.settings.domStorageEnabled = true
                wv.settings.blockNetworkImage = true
                wv.addJavascriptInterface(object {
                    @JavascriptInterface
                    fun done(text: String) { json = text; main.post { finish() } }

                    @JavascriptInterface
                    fun fail(text: String) { main.post { finish("js: $text") } }
                }, "SvitloBridge")
                var started = false
                fun afterToken() {
                    if (!allowed() || latch.count == 0L) return finish("cancelled")
                    if (needStreets) {
                        wv.evaluateJavascript("(function(){try{return JSON.stringify(DisconSchedule.streets)}catch(e){return null}})()") { r ->
                            streets = runCatching { (JSONTokener(r).nextValue() as? String)?.let { streetsFrom(JSONTokener(it).nextValue()) } }.getOrNull()
                            if (street == null) finish(if (streets == null) "no_streets" else null)
                        }
                    }
                    if (street != null) {
                        val body = JSONObject.quote(form(site, city, street))
                        wv.evaluateJavascript(
                            """
                            (function(){
                              var t=document.querySelector('meta[name=csrf-token]').content;
                              fetch('/ua/ajax',{method:'POST',credentials:'include',headers:{'X-CSRF-Token':t,'X-Requested-With':'XMLHttpRequest','Content-Type':'application/x-www-form-urlencoded; charset=UTF-8'},body:$body})
                                .then(function(r){return r.text()}).then(function(x){SvitloBridge.done(x)})
                                .catch(function(e){SvitloBridge.fail(String(e))});
                            })()
                            """.trimIndent(), null,
                        )
                    } else if (!needStreets) finish()
                }
                fun poll() {
                    if (latch.count == 0L) return
                    wv.evaluateJavascript("(function(){var m=document.querySelector('meta[name=csrf-token]');return m?m.content:null})()") { r ->
                        val t = runCatching { JSONTokener(r).nextValue() as? String }.getOrNull()
                        if (t != null) { csrf = t; afterToken() } else main.postDelayed({ poll() }, 800)
                    }
                }
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                        val u = request.url
                        val other = u.host != site.host || !allowed()
                        return if (other || skip.containsMatchIn(u.path.orEmpty())) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        if (!started) { started = true; poll() }
                    }
                }
                wv.loadUrl(site.page)
            } catch (e: Exception) {
                finish(e.message ?: e.javaClass.simpleName)
            }
        }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) error = "timeout"
        val cookies = runCatching {
            CookieManager.getInstance().getCookie(site.page).orEmpty().split(';').mapNotNull { p ->
                val kv = p.trim()
                if ('=' in kv) kv.substringBefore('=') to kv.substringAfter('=') else null
            }.toMap()
        }.getOrDefault(emptyMap())
        main.post { view?.run { stopLoading(); destroy() } }
        val ms = System.currentTimeMillis() - t0
        return Web(csrf, cookies, ua, streets, json?.takeIf { it.trim().startsWith("{") }, error ?: if (json != null && !json!!.trim().startsWith("{")) "not_json" else null, ms)
    }
}
