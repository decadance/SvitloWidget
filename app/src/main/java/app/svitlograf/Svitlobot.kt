package app.svitlograf

import app.svitlograf.Diagnostics.Code as Outcome
import app.svitlograf.Diagnostics.Stage as Step

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime

/**
 * Actual power state from a public SvitloBot Telegram channel (prototype).
 *
 * SvitloBot closed its map data to third-party apps on 1 Dec 2026, so we read the channel the user picked
 * through Telegram's public web preview (t.me/s/<channel>). The bot posts "🔴 08:30 Світло зникло" /
 * "🟢 10:41 Світло з'явилося" and, once a day, "Розклад: на сьогодні, 05.12.2026" with the group schedule
 * the channel is linked to, which tells us which region/group the channel follows.
 */
object Svitlobot {
    class Post(val id: Int, val at: Instant, val text: String)

    /** One switch, Kyiv wall-clock time. */
    data class Event(val on: Boolean, val at: LocalDateTime, val postId: Int, val previousMinutes: Int? = null) {
        fun closes(previous: Event): Boolean {
            if (previous.on == on || previous.at >= at || previous.postId >= postId) return false
            if (KYIV.rules.getValidOffsets(previous.at).size != 1 || KYIV.rules.getValidOffsets(at).size != 1) return false
            // Some channels skip post IDs. In that case require explicit duration evidence.
            return if (previousMinutes != null) kyivMillisBetween(previous.at, at) == previousMinutes * 60_000L
                else postId == previous.postId + 1
        }
    }

    private const val HISTORY_LIMIT = 64

    class Channel(
        val name: String,
        val title: String,
        val events: List<Event>,
        /** Days from the latest "Розклад" post. */
        val schedule: List<DaySlots>,
        val invalidLatest: Boolean = false,
    ) {
        val last: Event? get() = events.maxByOrNull { it.postId }
    }

    class Match(val region: String, val group: String)

    /** Stored per channel after each check. */
    data class State(
        val name: String,
        val title: String,
        val checkedAt: Long,
        val on: Boolean?,
        val since: LocalDateTime?,
        val region: String?,
        val group: String?,
        /** All groups whose schedule equals the channel's, "region|group" joined with ','. */
        val candidates: List<String>,
        val error: String?,
        /** Check attempt timestamp, including failed attempts (checkedAt is successful checks only). */
        val attemptedAt: Long = checkedAt,
        val history: List<Event> = emptyList(),
    ) {
        fun toJson(): String = JSONObject()
            .put("name", name).put("title", title).put("checkedAt", checkedAt)
            .put("on", on ?: JSONObject.NULL)
            .put("since", since?.toString() ?: JSONObject.NULL)
            .put("region", region ?: JSONObject.NULL).put("group", group ?: JSONObject.NULL)
            .put("candidates", candidates.joinToString(","))
            .put("error", error ?: JSONObject.NULL).put("attemptedAt", attemptedAt)
            .put("events", JSONArray().apply {
                for (e in history) put(JSONArray().put(e.postId).put(e.at.toString()).put(e.on).put(e.previousMinutes ?: JSONObject.NULL))
            })
            .toString()

        companion object {
            private fun events(rows: JSONArray?): List<Event> = runCatching {
                if (rows == null || rows.length() > HISTORY_LIMIT) return emptyList()
                List(rows.length()) { i ->
                    val row = rows.getJSONArray(i)
                    Event(row.getBoolean(2), LocalDateTime.parse(row.getString(1)), row.getInt(0),
                        row.optInt(3, -1).takeIf { it >= 0 })
                }
            }.getOrDefault(emptyList())

            fun fromJson(raw: String?): State? = runCatching {
                val o = JSONObject(raw ?: return null)
                fun str(k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
                State(
                    o.getString("name"), o.optString("title"), o.optLong("checkedAt"),
                    if (o.isNull("on")) null else o.getBoolean("on"),
                    str("since")?.let { LocalDateTime.parse(it) },
                    str("region"), str("group"),
                    o.optString("candidates").split(',').filter { it.isNotBlank() },
                    str("error"), o.optLong("attemptedAt", o.optLong("checkedAt")),
                    events(o.optJSONArray("events")),
                )
            }.getOrNull()
        }
    }

    private val nameRe = Regex("^[A-Za-z][A-Za-z0-9_]{3,31}$")
    private val linkRe = Regex("""(?:https?://)?(?:t|telegram)\.me/(?:s/)?[A-Za-z0-9_]+""")

    /** "https://t.me/s/name", "t.me/name/123", "@name" or "name" → "name"; null if it isn't a channel link. */
    fun channelName(input: String): String? {
        var s = input.trim().substringBefore('?').substringBefore('#')
        s = s.removePrefix("https://").removePrefix("http://").removePrefix("www.")
        if (s.startsWith("t.me/") || s.startsWith("telegram.me/")) {
            val parts = s.substringAfter('/').split('/').filter { it.isNotEmpty() }
            s = if (parts.firstOrNull() == "s") parts.getOrNull(1) ?: "" else parts.firstOrNull() ?: ""
        }
        s = s.removePrefix("@")
        return s.takeIf { nameRe.matches(it) }
    }

    /** Finds a t.me link inside shared text ("Подивіться канал https://t.me/x"). */
    fun channelInText(text: String): String? =
        linkRe.find(text)?.value?.let(::channelName)
            ?: channelName(text)

    // --- parsing t.me/s/ HTML ---

    private const val POST_MARKER = "data-post=\""
    private const val TEXT_MARKER = "<div class=\"tgme_widget_message_text"
    private const val TIME_MARKER = "<time datetime=\""
    private const val TITLE_MARKER = "<meta property=\"og:title\" content=\""

    fun parsePosts(html: String, channel: String? = null): List<Post> {
        val len = html.length
        val out = ArrayList<Post>(24)
        var pos = html.indexOf(POST_MARKER)
        while (pos >= 0) {
            val valStart = pos + POST_MARKER.length
            val quote = html.indexOf('"', valStart)
            if (quote < 0) break
            val nextPos = html.indexOf(POST_MARKER, quote + 1)
            val chunkEnd = if (nextPos >= 0) nextPos else len
            val slash = html.indexOf('/', valStart)
            val id = if (slash in (valStart + 1) until quote) parsePositiveInt(html, slash + 1, quote) else -1
            if (id > 0 && (channel == null || html.substring(valStart, slash).equals(channel, ignoreCase = true))) {
                val tDiv = html.indexOf(TEXT_MARKER, quote + 1)
                if (tDiv in 0 until chunkEnd) {
                    val tGt = html.indexOf('>', tDiv + TEXT_MARKER.length)
                    val tEnd = if (tGt in 0 until chunkEnd) html.indexOf("</div>", tGt + 1) else -1
                    if (tEnd in 0 until chunkEnd) {
                        val timeIdx = html.indexOf(TIME_MARKER, quote + 1)
                        if (timeIdx in 0 until chunkEnd) {
                            val dtStart = timeIdx + TIME_MARKER.length
                            val dtEnd = html.indexOf('"', dtStart)
                            if (dtEnd in dtStart until chunkEnd) {
                                val at = runCatching { OffsetDateTime.parse(html.substring(dtStart, dtEnd)).toInstant() }.getOrNull()
                                if (at != null) {
                                    out.add(Post(id, at, plain(html, tGt + 1, tEnd)))
                                }
                            }
                        }
                    }
                }
            }
            pos = nextPos
        }
        return out
    }

    private fun parsePositiveInt(s: String, start: Int, end: Int): Int {
        if (start >= end) return -1
        var v = 0
        for (i in start until end) {
            val d = s[i] - '0'
            if (d !in 0..9) return -1
            if (v > (Int.MAX_VALUE - d) / 10) return -1
            v = v * 10 + d
        }
        return v
    }

    fun plain(html: String): String = plain(html, 0, html.length)

    private fun plain(html: String, start: Int, end: Int): String {
        val sb = StringBuilder(end - start)
        var i = start
        while (i < end) {
            val c = html[i]
            if (c == '<') {
                val close = html.indexOf('>', i + 1)
                if (close < 0 || close >= end) {
                    sb.append(c); i++; continue
                }
                if (i + 2 < close && html[i + 1] == 'b' && html[i + 2] == 'r') {
                    var k = i + 3
                    while (k < close && html[k].isWhitespace()) k++
                    if (k == close || (html[k] == '/' && k + 1 == close)) sb.append('\n')
                }
                i = close + 1
            } else if (c == '&') {
                when {
                    html.regionMatches(i, "&#39;", 0, 5) -> { sb.append('\''); i += 5 }
                    html.regionMatches(i, "&#039;", 0, 6) -> { sb.append('\''); i += 6 }
                    html.regionMatches(i, "&apos;", 0, 6) -> { sb.append('\''); i += 6 }
                    html.regionMatches(i, "&quot;", 0, 6) -> { sb.append('"'); i += 6 }
                    html.regionMatches(i, "&nbsp;", 0, 6) -> { sb.append(' '); i += 6 }
                    html.regionMatches(i, "&lt;", 0, 4) -> { sb.append('<'); i += 4 }
                    html.regionMatches(i, "&gt;", 0, 4) -> { sb.append('>'); i += 4 }
                    html.regionMatches(i, "&amp;", 0, 5) -> { sb.append('&'); i += 5 }
                    else -> { sb.append(c); i++ }
                }
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private val eventRe = Regex("""(?<!\d)(\d{1,2}):(\d{2})\s+Світло\s+(зникло|з.явилося)""")

    private val durationRe = Regex("""(Воно було|Його не було)\s+(?:(\d{1,3})\s*год\s*)?(\d{1,2})\s*хв(?![\p{L}\d])""")

    fun event(post: Post): Event? {
        val m = eventRe.find(post.text) ?: return null
        val posted = LocalDateTime.ofInstant(post.at, KYIV)
        val hour = m.groupValues[1].toInt()
        val minute = m.groupValues[2].toInt()
        if (hour > 23 || minute > 59) return null
        var at = posted.toLocalDate().atTime(hour, minute)
        // "23:58 Світло зникло" posted at 00:03 belongs to the day before.
        if (at.isAfter(posted.plusMinutes(10))) at = at.minusDays(1)
        val on = m.groupValues[3] != "зникло"
        val duration = durationRe.find(post.text, m.range.last + 1)?.groupValues?.let { groups ->
            val minutes = groups[3].toInt()
            if (minutes >= 60 || (groups[1] == "Його не було") != on) null
            else (groups[2].toIntOrNull() ?: 0) * 60 + minutes
        }
        return Event(on, at, post.id, duration)
    }

    private val dayRe = Regex("""на\s+(?:сьогодні|завтра)[^0-9]*(\d{2})\.(\d{2})\.(\d{4})""")
    private val rangeRe = Regex("""(\d{1,2}):(\d{2})\s*[-–—]\s*(\d{1,2}):(\d{2})""")

    /** Days from a "Розклад:" post; a day with no ranges listed means no outages. */
    fun schedule(text: String): List<DaySlots> {
        if (!text.contains("Розклад")) return emptyList()
        val out = mutableListOf<DaySlots>()
        var date: LocalDate? = null
        var off = BooleanArray(SLOTS)
        fun flush() { date?.let { out += DaySlots(it, off) } }
        for (line in text.lines()) {
            val d = dayRe.find(line)
            if (d != null) {
                flush()
                date = runCatching { LocalDate.of(d.groupValues[3].toInt(), d.groupValues[2].toInt(), d.groupValues[1].toInt()) }.getOrNull()
                off = BooleanArray(SLOTS)
                continue
            }
            if (date == null) continue
            rangeRe.findAll(line).forEach { r ->
                val from = r.groupValues[1].toInt() * 60 + r.groupValues[2].toInt()
                // "22:00 - 02:00" runs past midnight: this day's part ends at 24:00.
                val to = (r.groupValues[3].toInt() * 60 + r.groupValues[4].toInt()).let { if (it <= from) 24 * 60 else it }
                val a = (from / 30).coerceIn(0, SLOTS)
                val b = ((to + 29) / 30).coerceIn(0, SLOTS)
                for (i in a until b) off[i] = true
            }
        }
        flush()
        return out
    }

    fun parseChannel(name: String, html: String): Channel {
        val posts = parsePosts(html, name)
        val tIdx = html.indexOf(TITLE_MARKER)
        val title = if (tIdx >= 0) {
            val s = tIdx + TITLE_MARKER.length
            val e = html.indexOf('"', s)
            if (e >= s) plain(html, s, e) else name
        } else name
        var bestSchedId = Int.MIN_VALUE
        var sched: List<DaySlots> = emptyList()
        val events = ArrayList<Event>(posts.size)
        var invalidId = -1
        for (i in posts.indices) {
            val p = posts[i]
            val e = event(p)
            if (e != null) events.add(e)
            else if (eventRe.containsMatchIn(p.text)) invalidId = maxOf(invalidId, p.id)
            if (p.id > bestSchedId && p.text.contains("Розклад")) {
                val parsed = schedule(p.text)
                if (parsed.isNotEmpty()) { bestSchedId = p.id; sched = parsed }
            }
        }
        events.sortBy { it.postId }
        return Channel(name, title, events, sched, invalidId >= (events.lastOrNull()?.postId ?: 0))
    }

    /** Groups whose published schedule equals the channel's on every day both know (at least one). */
    fun matches(feed: Feed, schedule: List<DaySlots>): List<Match> {
        val wantedSize = schedule.size
        if (wantedSize == 0) return emptyList()
        val wDate0 = schedule[0].date
        val wOff0 = schedule[0].off
        val wDate1 = if (wantedSize >= 2) schedule[1].date else null
        val wOff1 = if (wantedSize >= 2) schedule[1].off else null
        val wantedMap = if (wantedSize > 2) HashMap<LocalDate, BooleanArray>(wantedSize * 2).apply {
            for (d in schedule) put(d.date, d.off)
        } else null
        val out = ArrayList<Match>()
        for (r in feed.regions) {
            val startSize = out.size
            for ((g, days) in r.groups) {
                var common = 0
                var ok = true
                for (di in days.indices) {
                    val d = days[di]
                    val target = when {
                        wantedMap != null -> wantedMap[d.date]
                        d.date == wDate0 -> wOff0
                        wDate1 != null && d.date == wDate1 -> wOff1
                        else -> null
                    }
                    if (target != null) {
                        common++
                        if (!d.off.contentEquals(target)) { ok = false; break }
                    }
                }
                if (ok && common > 0) out.add(Match(r.id, g))
            }
            if (out.size - startSize > 1) {
                out.subList(startSize, out.size).sortWith { a, b -> GroupOrder.compare(a.group, b.group) }
            }
        }
        return out
    }

    /** Constrain schedule inference to a manually selected region (identical schedules can cross regions). */
    fun pick(matches: List<Match>, place: Place?): Match? {
        val regional = if (place?.region == null) matches else matches.filter { it.region == place.region }
        return regional.firstOrNull { it.region == place?.region && it.group == place?.group } ?: regional.singleOrNull()
    }

    // --- network + storage ---

    fun fetch(name: String): String {
        val conn = (URL("https://t.me/s/$name").openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "svitlograf-android")
        }
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) throw IllegalStateException("HTTP $code")
            return conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    fun check(ctx: Context, name: String, place: Place?, trace: Int = 0,
              fetchPage: (String) -> String = ::fetch): State {
        val started = Diagnostics.clock()
        var failure: Outcome? = null
        val attempted = System.currentTimeMillis()
        val state = try {
            val ch = parseChannel(name, fetchPage(name))
            if (ch.invalidLatest || (ch.events.isEmpty() && ch.schedule.isEmpty())) {
                State(name, ch.title, 0, null, null, null, null, emptyList(),
                    if (ch.invalidLatest) "invalid_event" else "no_posts", attempted)
            } else {
                val all = Store.load(ctx)?.let { matches(it, ch.schedule) }.orEmpty()
                val m = pick(all, place)
                State(
                    name, ch.title, System.currentTimeMillis(), ch.last?.on, ch.last?.at, m?.region, m?.group,
                    all.map { "${it.region}|${it.group}" }, null, attempted, ch.events,
                )
            }
        } catch (e: Exception) {
            failure = Diagnostics.reason(e)
            State(name, name, 0, null, null, null, null, emptyList(),
                e.message ?: e.javaClass.simpleName, attempted)
        }
        val saved = record(ctx, state)
        Diagnostics.event(ctx, Step.CHANNEL, failure ?: when {
            saved.error != null || saved.on == null -> Outcome.NO_EVENT
            Facts.fresh(saved, System.currentTimeMillis()) == null -> Outcome.STALE
            else -> Outcome.OK
        }, trace, started)
        return saved
    }

    /** Merge a verified page separately from the state transition it reports. */
    internal fun merge(old: State?, next: State): State {
        if (old != null && next.attemptedAt < old.attemptedAt) return old
        val invalid = next.on != null && (next.since == null ||
            next.since.atZone(KYIV).toInstant().toEpochMilli() > next.checkedAt)
        val regressed = old?.since != null && next.since != null &&
            (next.since < old.since || (next.since == old.since && next.on != old.on))
        val checked = LocalDateTime.ofInstant(Instant.ofEpochMilli(next.checkedAt), KYIV)
        val cutoff = checked.toLocalDate().minusDays(1).atStartOfDay()
        val combined = (old?.history.orEmpty() + next.history)
            .filter { it.at >= cutoff }.distinct().sortedBy { it.postId }
        val conflict = combined.zipWithNext().any { (a, b) ->
            a.postId == b.postId || a.at > b.at || (a.at == b.at && a.on != b.on)
        }
        val error = next.error ?: when {
            invalid || conflict || next.history.any { it.at > checked } -> "invalid_event"
            regressed -> "outdated_event"
            else -> null
        }
        if (error != null) {
            return old?.copy(error = error, attemptedAt = next.attemptedAt)
                ?: next.copy(checkedAt = 0, on = null, since = null, error = error, history = emptyList())
        }
        val history = combined.takeLast(HISTORY_LIMIT)
        if (next.on == null && old?.on != null) {
            // A parsed schedule-only page confirms the channel was reachable, not a new transition.
            return next.copy(on = old.on, since = old.since, history = history)
        }
        return next.copy(history = history)
    }

    internal fun shouldNotify(old: State?, saved: State, nowMs: Long): Boolean =
        old?.on != null && saved.on != null && old.on != saved.on &&
            old.since != null && saved.since != null && saved.since > old.since &&
            Facts.fresh(saved, nowMs) != null &&
            nowMs - saved.since.atZone(KYIV).toInstant().toEpochMilli() in 0..60 * 60_000L

    internal fun record(ctx: Context, next: State): State = synchronized(Prefs.placeLock) {
        val name = next.name
        if (Prefs(ctx).places.none { it.channel == name }) return next
        val old = state(ctx, name)
        val saved = merge(old, next)
        if (saved === old) return saved
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit { putString("sb_$name", saved.toJson()) }
        if (shouldNotify(old, saved, System.currentTimeMillis()) && old != null) {
            for (p in Prefs(ctx).places) {
                if (p.channel == name && (if (saved.on == true) p.notifyOn else p.notifyOff))
                    Notifier.powerChanged(ctx, p, saved)
            }
        }
        saved
    }

    private val stateCache = java.util.concurrent.ConcurrentHashMap<String, Pair<String, State?>>()

    internal fun forgetCached(name: String) { stateCache.remove(name) }

    fun state(ctx: Context, name: String?): State? {
        if (name == null) return null
        val raw = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString("sb_$name", null) ?: return null
        val cached = stateCache[name]
        if (cached != null && (cached.first === raw || cached.first == raw)) return cached.second
        return State.fromJson(raw)?.takeIf { it.name == name }.also { stateCache[name] = raw to it }
    }

    /** Called from the periodic sync: one request per distinct channel. */
    fun syncAll(ctx: Context, trace: Int = 0) {
        val places = Prefs(ctx).places
        val channels = places.mapNotNull { it.channel }.distinct()
        if (channels.size <= 1) {
            channels.forEach { name -> check(ctx, name, places.firstOrNull { it.channel == name }, trace) }
            return
        }
        val pool = java.util.concurrent.Executors.newFixedThreadPool(minOf(4, channels.size))
        try {
            channels.map { name ->
                val place = places.firstOrNull { it.channel == name }
                pool.submit { check(ctx, name, place, trace) }
            }.forEach { runCatching { it.get() } }
        } finally {
            pool.shutdown()
        }
    }

}
