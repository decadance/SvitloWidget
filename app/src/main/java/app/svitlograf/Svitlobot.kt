package app.svitlograf

import android.content.Context
import androidx.core.content.edit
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
    class Event(val on: Boolean, val at: LocalDateTime, val postId: Int)

    class Channel(
        val name: String,
        val title: String,
        val events: List<Event>,
        /** Days from the latest "Розклад" post. */
        val schedule: List<DaySlots>,
    ) {
        val last: Event? get() = events.maxByOrNull { it.postId }
    }

    class Match(val region: String, val group: String)

    /** Stored per channel after each check. */
    class State(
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
    ) {
        fun toJson(): String = JSONObject()
            .put("name", name).put("title", title).put("checkedAt", checkedAt)
            .put("on", on ?: JSONObject.NULL)
            .put("since", since?.toString() ?: JSONObject.NULL)
            .put("region", region ?: JSONObject.NULL).put("group", group ?: JSONObject.NULL)
            .put("candidates", candidates.joinToString(","))
            .put("error", error ?: JSONObject.NULL)
            .toString()

        companion object {
            fun fromJson(raw: String?): State? = runCatching {
                val o = JSONObject(raw ?: return null)
                fun str(k: String) = if (o.isNull(k)) null else o.optString(k).ifEmpty { null }
                State(
                    o.getString("name"), o.optString("title"), o.optLong("checkedAt"),
                    if (o.isNull("on")) null else o.getBoolean("on"),
                    str("since")?.let { LocalDateTime.parse(it) },
                    str("region"), str("group"),
                    o.optString("candidates").split(',').filter { it.isNotBlank() },
                    str("error"),
                )
            }.getOrNull()
        }
    }

    private val nameRe = Regex("^[A-Za-z][A-Za-z0-9_]{3,31}$")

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
        Regex("""(?:https?://)?(?:t|telegram)\.me/(?:s/)?[A-Za-z0-9_]+""").find(text)?.value?.let(::channelName)
            ?: channelName(text)

    // --- parsing t.me/s/ HTML ---

    private val postRe = Regex("""data-post="[^"/]+/(\d+)"""")
    private val textRe = Regex("""<div class="tgme_widget_message_text[^"]*"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
    private val timeRe = Regex("""<time datetime="([^"]+)"""")
    private val titleRe = Regex("""<meta property="og:title" content="([^"]*)"""")

    fun parsePosts(html: String): List<Post> {
        val starts = postRe.findAll(html).toList()
        return starts.mapIndexedNotNull { i, m ->
            val end = starts.getOrNull(i + 1)?.range?.first ?: html.length
            val chunk = html.substring(m.range.first, end)
            val text = textRe.find(chunk)?.groupValues?.get(1) ?: return@mapIndexedNotNull null
            val at = timeRe.find(chunk)?.groupValues?.get(1)
                ?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: return@mapIndexedNotNull null
            Post(m.groupValues[1].toInt(), at, plain(text))
        }
    }

    fun plain(html: String): String = html
        .replace(Regex("<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&#39;", "'").replace("&#039;", "'").replace("&apos;", "'")
        .replace("&quot;", "\"").replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&amp;", "&")

    private val eventRe = Regex("""(\d{1,2}):(\d{2})\s+Світло\s+(зникло|з.явилося)""")

    fun event(post: Post): Event? {
        val m = eventRe.find(post.text) ?: return null
        val posted = LocalDateTime.ofInstant(post.at, KYIV)
        var at = posted.toLocalDate().atTime(m.groupValues[1].toInt().coerceIn(0, 23), m.groupValues[2].toInt().coerceIn(0, 59))
        // "23:58 Світло зникло" posted at 00:03 belongs to the day before.
        if (at.isAfter(posted.plusMinutes(10))) at = at.minusDays(1)
        return Event(m.groupValues[3] != "зникло", at, post.id)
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
        val posts = parsePosts(html)
        val title = titleRe.find(html)?.groupValues?.get(1)?.let(::plain) ?: name
        val sched = posts.sortedByDescending { it.id }.firstNotNullOfOrNull { p -> schedule(p.text).takeIf { it.isNotEmpty() } }.orEmpty()
        return Channel(name, title, posts.mapNotNull(::event).sortedBy { it.postId }, sched)
    }

    /** Groups whose published schedule equals the channel's on every day both know (at least one). */
    fun matches(feed: Feed, schedule: List<DaySlots>): List<Match> {
        if (schedule.isEmpty()) return emptyList()
        val wanted = schedule.associate { it.date to it.signature }
        return feed.regions.flatMap { r ->
            r.sortedGroups.mapNotNull { g ->
                val common = r.days(g).filter { it.date in wanted }
                if (common.isNotEmpty() && common.all { wanted[it.date] == it.signature }) Match(r.id, g) else null
            }
        }
    }

    /** The channel's group: the place's own if it is among the matches, else the only match. */
    fun pick(matches: List<Match>, place: Place?): Match? =
        matches.firstOrNull { it.region == place?.region && it.group == place?.group } ?: matches.singleOrNull()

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

    fun check(ctx: Context, name: String, place: Place?): State {
        val now = System.currentTimeMillis()
        val state = try {
            val ch = parseChannel(name, fetch(name))
            if (ch.events.isEmpty() && ch.schedule.isEmpty()) {
                State(name, ch.title, now, null, null, null, null, emptyList(), "no_posts")
            } else {
                val all = Store.load(ctx)?.let { matches(it, ch.schedule) }.orEmpty()
                val m = pick(all, place)
                State(
                    name, ch.title, now, ch.last?.on, ch.last?.at, m?.region, m?.group,
                    all.map { "${it.region}|${it.group}" }, null,
                )
            }
        } catch (e: Exception) {
            // Keep the last known state, only note the error.
            val old = state(ctx, name)
            State(
                name, old?.title ?: name, old?.checkedAt ?: 0, old?.on, old?.since, old?.region, old?.group,
                old?.candidates.orEmpty(), e.message ?: e.javaClass.simpleName,
            )
        }
        ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).edit { putString("sb_$name", state.toJson()) }
        return state
    }

    fun state(ctx: Context, name: String?): State? =
        if (name == null) null else State.fromJson(ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE).getString("sb_$name", null))

    /** Called from the periodic sync: one request per distinct channel. */
    fun syncAll(ctx: Context) {
        val places = Prefs(ctx).places
        places.mapNotNull { it.channel }.distinct().forEach { name ->
            check(ctx, name, places.firstOrNull { it.channel == name })
        }
    }

    /** Fact older than this is not shown as current. */
    const val FRESH_MS = 60 * 60_000L
}
