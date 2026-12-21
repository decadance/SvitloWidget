package app.svitlograf

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.time.LocalDate
import java.time.LocalDateTime

const val STALE_MS = 60 * 60_000L

private val stampDayHm = java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm", java.util.Locale.US)

/** "15:34" for today, "08.12 15:34" for an older day (Kyiv time). */
fun kyivStamp(ms: Long): String {
    val t = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(ms), KYIV)
    return if (t.toLocalDate() == LocalDate.now(KYIV)) formatHm(t.hour, t.minute) else t.format(stampDayHm)
}

const val SOURCE_URL =
    "https://raw.githubusercontent.com/chaichuk/UA-power-outages-monitor/main/artifacts/last-message.json"

class Prefs(private val ctx: Context) {
    private val sp: SharedPreferences = ctx.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    init {
        migrate()
    }

    // --- places ---

    val places: List<Place>
        get() {
            val raw = sp.getString("places", null)
            if (raw != null) {
                val c = placesCache
                if (c != null && (c.first === raw || c.first == raw)) return c.second
                val parsed = Place.listFromJson(raw)
                if (parsed.isNotEmpty()) {
                    placesCache = raw to parsed
                    return parsed
                }
            }
            // Unreadable or empty list: start over with one empty address rather than crash.
            val next = sp.getInt("next_place_id", 1)
            val init = listOf(Place(next, "", null, null))
            val json = Place.listToJson(init)
            sp.edit { putString("places", json); putInt("next_place_id", next + 1) }
            placesCache = json to init
            return init
        }

    fun place(id: Int): Place? = places.firstOrNull { it.id == id }

    private fun savePlaces(list: List<Place>) = sp.edit { putString("places", Place.listToJson(list)) }

    fun addPlace(name: String = ""): Place {
        val current = places
        val next = sp.getInt("next_place_id", 1)
        val p = Place(next, name, null, null)
        sp.edit {
            putInt("next_place_id", next + 1)
            putString("places", Place.listToJson(current + p))
        }
        return p
    }

    fun updatePlace(p: Place) = savePlaces(places.map { if (it.id == p.id) p else it })

    /** Removes a place; widgets showing it fall back to the first remaining one. Keeps at least one place. */
    fun deletePlace(id: Int) {
        val rest = places.filter { it.id != id }
        if (rest.isEmpty()) return
        sp.edit {
            putString("places", Place.listToJson(rest))
            sp.all.keys.filter { it.startsWith("widget_") && sp.getInt(it, -1) == id }.forEach { remove(it) }
            if (selectedPlace == id) putInt("selected_place", rest.first().id)
        }
    }

    var selectedPlace: Int
        get() = if (sp.contains("selected_place")) sp.getInt("selected_place", 1) else (places.firstOrNull()?.id ?: 1)
        set(v) = sp.edit { putInt("selected_place", v) }

    fun bindWidget(widgetId: Int, placeId: Int) = sp.edit { putInt("widget_$widgetId", placeId) }
    fun unbindWidget(widgetId: Int) = sp.edit {
        remove("widget_$widgetId")
        sp.all.keys.filter { it.startsWith("ws_${widgetId}_") }.forEach { remove(it) }
    }
    fun isBound(widgetId: Int) = sp.contains("widget_$widgetId")

    /** The place a widget shows; unbound widgets (e.g. placed before 1.1) show the first place. */
    fun placeForWidget(widgetId: Int): Place? {
        val all = places
        val id = sp.getInt("widget_$widgetId", -1)
        return all.firstOrNull { it.id == id } ?: all.firstOrNull()
    }

    fun widgetsFor(placeId: Int): List<Int> =
        sp.all.filter { (k, v) -> k.startsWith("widget_") && v == placeId }.keys.mapNotNull { it.removePrefix("widget_").toIntOrNull() }

    // --- global settings and state ---

    var minutesBefore: Int
        get() = sp.getInt("minutes_before", 15)
        set(v) = sp.edit { putInt("minutes_before", v) }
    var fetchedAt: Long
        get() = sp.getLong("fetched_at", 0)
        set(v) = sp.edit { putLong("fetched_at", v) }
    var lastError: String?
        get() = sp.getString("last_error", null)
        set(v) = sp.edit { putString("last_error", v) }
    var etag: String?
        get() = sp.getString("etag", null)
        set(v) = sp.edit { putString("etag", v) }

    fun recordFetch(newEtag: String?, nowMs: Long) = sp.edit {
        putString("etag", newEtag)
        putLong("fetched_at", nowMs)
        putString("last_error", null)
    }

    fun recordNotModified(nowMs: Long) = sp.edit {
        putLong("fetched_at", nowMs)
        putString("last_error", null)
    }

    /** Last successful check of the Volyn fallback ([Volyn]); 0 when the main feed has Volyn. */
    var volynFetchedAt: Long
        get() = sp.getLong("volyn_fetched_at", 0)
        set(v) = sp.edit { putLong("volyn_fetched_at", v) }
    var volynSiteAt: Long
        get() = sp.getLong("volyn_site_at", 0)
        set(v) = sp.edit { putLong("volyn_site_at", v) }
    /** Volyn schedule picture path per date, so an unchanged picture isn't downloaded again. */
    var volynPictures: Map<String, String>
        get() = runCatching {
            val o = JSONObject(sp.getString("volyn_pictures", null) ?: return emptyMap())
            o.keys().asSequence().associateWith { o.getString(it) }
        }.getOrDefault(emptyMap())
        set(v) = sp.edit { putString("volyn_pictures", JSONObject(v).toString()) }

    /** True when the source dropped [region] (or days of [group]) or its data could not be refreshed for over an hour. */
    fun isStale(region: String?, group: String? = null): Boolean = heldAt(region, group) != null ||
        Backup.fetchedAt(ctx, region, group) == 0L ||
        fetchedAt(region, group).let { it > 0 && System.currentTimeMillis() - it > STALE_MS }

    /** When the held data shown for [region] / [group] was last seen; null when it isn't held ([Held]). */
    fun heldAt(region: String?, group: String? = null): Long? =
        if (Backup.fetchedAt(ctx, region, group) != null) null else Held.heldAt(ctx, region, group)

    /** When the data shown for [region] / [group] was last checked. */
    fun fetchedAt(region: String?, group: String? = null): Long = when {
        region == Volyn.ID && volynFetchedAt > 0 -> volynFetchedAt
        else -> Backup.fetchedAt(ctx, region, group)?.takeIf { it > 0 } ?: Held.heldAt(ctx, region, group) ?: fetchedAt
    }

    fun lastReminded(key: String): Long = sp.getLong("reminded_$key", 0)
    fun setLastReminded(key: String, startMs: Long) = sp.edit { putLong("reminded_$key", startMs) }

    var liveUpdates: Boolean
        get() = sp.getBoolean("live_updates", false)
        set(v) = sp.edit { putBoolean("live_updates", v) }
    fun liveDismissed(key: String): Long = sp.getLong("live_dismissed_$key", 0)
    fun setLiveDismissed(key: String, startMs: Long) = sp.edit { putLong("live_dismissed_$key", startMs) }
    /** Ids of live notifications currently shown, so ended ones get removed. */
    var liveIds: Set<Int>
        get() = sp.getStringSet("live_ids", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("live_ids", v.map { it.toString() }.toSet()) }

    /** Widget look per size, an index into [Compact.Bucket]'s choices: the app-wide setting. */
    fun widgetVariant(b: Compact.Bucket): Int = sp.getInt("look_${b.key}", b.default).coerceIn(0, b.count - 1)
    fun setWidgetVariant(b: Compact.Bucket, v: Int) = sp.edit { putInt("look_${b.key}", v) }

    /** One widget's own look at one size, or null to follow the app setting. Earlier builds kept the 4×3+ look under "big". */
    fun widgetOverride(widgetId: Int, b: Compact.Bucket): Int? {
        val key = "ws_${widgetId}_${b.key}".takeIf { sp.contains(it) }
            ?: "ws_${widgetId}_big".takeIf { b == Compact.Bucket.S43 && sp.contains(it) }
        return key?.let { sp.getInt(it, 0).coerceIn(0, b.count - 1) }
    }
    fun setWidgetOverride(widgetId: Int, b: Compact.Bucket, v: Int?) = sp.edit {
        if (b == Compact.Bucket.S43) remove("ws_${widgetId}_big")
        if (v == null) remove("ws_${widgetId}_${b.key}") else putInt("ws_${widgetId}_${b.key}", v)
    }
    /** Whether a widget added from a picker preset already took the preset's look (see [Widget.lookFor]). */
    fun presetSeeded(widgetId: Int) = sp.contains("ws_${widgetId}_seeded")
    fun setPresetSeeded(widgetId: Int) = sp.edit { putBoolean("ws_${widgetId}_seeded", true) }

    /** The look a widget shows at a size: its own choice if it has one, else the app setting. */
    fun widgetStyle(widgetId: Int, b: Compact.Bucket): Int = widgetOverride(widgetId, b) ?: widgetVariant(b)

    /** Prototype builds only: a fake outage used by the live notification instead of the schedule. */
    var debugOutage: Interval?
        get() = sp.getString("debug_outage", null)?.split(',')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 2 }?.let { (a, b) ->
            Interval(LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(a), KYIV), LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(b), KYIV))
        }
        set(v) = sp.edit {
            if (v == null) remove("debug_outage")
            else putString("debug_outage", "${v.start.atZone(KYIV).toInstant().toEpochMilli()},${v.end.atZone(KYIV).toInstant().toEpochMilli()}")
        }

    var shortcutsSig: String?
        get() = sp.getString("shortcuts_sig", null)
        set(v) = sp.edit { putString("shortcuts_sig", v) }
    /** Generated picker preview per widget provider ([key] "" is the base widget, as stored before presets). */
    fun previewSig(key: String): String? = sp.getString("preview_sig$key", null)
    fun previewAt(key: String): Long = sp.getLong("preview_at$key", 0)
    fun setPreview(key: String, sig: String, at: Long) = sp.edit { putString("preview_sig$key", sig); putLong("preview_at$key", at) }

    fun emergencySeen(region: String): Boolean = sp.getBoolean("emergency_$region", false)
    fun setEmergencySeen(region: String, v: Boolean) = sp.edit { putBoolean("emergency_$region", v) }

    /** Request codes of reminder alarms that may be pending, so removed places' alarms get cancelled. */
    var reminderCodes: Set<Int>
        get() = sp.getStringSet("reminder_codes", emptySet())!!.mapNotNull { it.toIntOrNull() }.toSet()
        set(v) = sp.edit { putStringSet("reminder_codes", v.map { it.toString() }.toSet()) }

    private fun seenKey(region: String, group: String) = "seen_${region}_$group"

    fun seen(region: String, group: String): Map<LocalDate, String>? = runCatching {
        val raw = sp.getString(seenKey(region, group), null) ?: return null
        val o = JSONObject(raw)
        o.keys().asSequence().associate { LocalDate.parse(it) to o.getString(it) }
    }.getOrNull()

    fun setSeen(region: String, group: String, map: Map<LocalDate, String>) {
        val o = JSONObject()
        map.forEach { (k, v) -> o.put(k.toString(), v) }
        sp.edit { putString(seenKey(region, group), o.toString()) }
    }

    // --- app updates (GitHub build only) ---

    var updateCheckedAt: Long
        get() = sp.getLong("update_checked_at", 0)
        set(v) = sp.edit { putLong("update_checked_at", v) }
    var availableUpdate: String?
        get() = sp.getString("update_available", null)
        set(v) = sp.edit { putString("update_available", v) }
    var updateNotified: Int
        get() = sp.getInt("update_notified", 0)
        set(v) = sp.edit { putInt("update_notified", v) }

    /** 1.0 kept a single region/group; turn it into the first place. Runs once. */
    private fun migrate() {
        if (sp.contains("places") || !sp.contains("region")) return
        val first = Place(
            id = 1,
            name = "",
            region = sp.getString("region", null),
            group = sp.getString("group", null),
            notifyChanges = sp.getBoolean("notify_changes", true),
            notifyBefore = sp.getBoolean("notify_before", true),
        )
        sp.edit {
            putString("places", Place.listToJson(listOf(first)))
            putInt("next_place_id", 2)
            if (first.region != null) putBoolean("emergency_${first.region}", sp.getBoolean("emergency_seen", false))
            if (first.scheduleKey != null) putLong("reminded_${first.scheduleKey}", sp.getLong("last_reminded", 0))
            listOf("region", "group", "notify_changes", "notify_before", "emergency_seen", "last_reminded").forEach { remove(it) }
        }
    }

    companion object {
        const val NAME = "svitlograf"
        @Volatile private var placesCache: Pair<String, List<Place>>? = null
    }
}

internal fun File.replaceCache(dst: File) {
    java.nio.file.Files.move(toPath(), dst.toPath(), java.nio.file.StandardCopyOption.ATOMIC_MOVE,
        java.nio.file.StandardCopyOption.REPLACE_EXISTING)
}

object Store {
    private fun file(ctx: Context) = File(ctx.filesDir, "feed.json")
    private fun stamp(f: File) = f.lastModified() xor f.length()

    private class Merged(val main: Long, val volyn: Long, val backup: Long, val held: Long, val feed: Feed?)

    @Volatile private var cache: Pair<Long, Feed>? = null
    @Volatile private var merged: Merged? = null

    /**
     * The main feed plus the Volyn fallback when the feed has no Volyn, the backup ([Backup]) for regions
     * it lacks, plus whatever else the feed dropped ([Held]).
     */
    fun load(ctx: Context): Feed? {
        val f = file(ctx)
        val mainStamp = if (f.exists()) stamp(f) else 0L
        val volynStamp = Volyn.stamp(ctx)
        val backupStamp = Backup.stamp(ctx)
        val heldStamp = Held.stamp(ctx)
        val m = merged
        if (m != null && m.main == mainStamp && m.volyn == volynStamp && m.backup == backupStamp && m.held == heldStamp) {
            return m.feed
        }
        val base = if (mainStamp == 0L) null else loadMain(f, mainStamp)
        val withVolyn = Volyn.merge(base, if (volynStamp == 0L) null else Volyn.load(ctx))
        val withHeld = Held.merge(withVolyn, Held.load(ctx))
        val extra = Backup.load(ctx)
        val missing = extra.filter { withVolyn?.region(it.id) == null }.map { it.id }
        return Backup.merge(withHeld, extra, Backup.overrides(ctx) + missing).also {
            merged = Merged(mainStamp, volynStamp, backupStamp, heldStamp, it)
        }
    }

    private fun loadMain(ctx: Context): Feed? {
        val f = file(ctx)
        return if (!f.exists()) null else loadMain(f, stamp(f))
    }

    private fun loadMain(f: File, s: Long): Feed? = runCatching {
        cache?.takeIf { it.first == s }?.second ?: Parser.parse(f.readText()).also { cache = s to it }
    }.getOrNull()

    sealed class Result {
        object Unchanged : Result()
        class Updated(val feed: Feed) : Result()
        class Failed(val error: String) : Result()
    }

    fun fetch(ctx: Context, get: (String, String?) -> Net.Reply = { url, tag -> Net.get(url, etag = tag) }): Result {
        val prefs = Prefs(ctx)
        val dst = file(ctx)
        val tmp = File(ctx.filesDir, "feed.json.tmp")
        val host = Net.host(SOURCE_URL)
        return try {
            val tag = if (dst.exists() && storedDay(ctx) != null && loadMain(ctx) != null) prefs.etag else null
            val reply = get(SOURCE_URL, tag)
            val now = System.currentTimeMillis()
            if (reply.code == HttpURLConnection.HTTP_NOT_MODIFIED) {
                require(tag != null)
                if (!mainFrozen(ctx)) prefs.recordNotModified(now)
                Result.Unchanged
            } else {
                val old = if (dst.exists()) dst.readText() else null
                val (feed, day) = parseFresh(reply.body, old)
                require(day <= LocalDate.now(KYIV)) { "future feed" }
                tmp.writeText(reply.body)
                Held.update(ctx, old, prefs.fetchedAt, reply.body)
                tmp.replaceCache(dst)
                cache = stamp(dst) to feed
                merged = null
                if (frozen(day)) prefs.etag = reply.etag else prefs.recordFetch(reply.etag, now)
                Result.Updated(feed)
            }.also { SourceHealth.record(ctx, "feed", true, host) }
        } catch (e: Exception) {
            tmp.delete()
            val msg = e.message ?: e.javaClass.simpleName
            prefs.lastError = msg
            SourceHealth.record(ctx, "feed", false, host, e.javaClass.simpleName)
            Result.Failed(msg)
        }
    }

    private val dayRe = Regex("\"date_today\"\\s*:\\s*\"(\\d{4}-\\d{2}-\\d{2})\"")

    /** The feed's own "date_today"; null when it has none. */
    fun feedDay(text: String): LocalDate? = dayRe.find(text)?.groups?.get(1)?.value?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Parses a feed and refuses one undated or older than the stored feed, so a lagging mirror can't replace it. */
    internal fun parseFresh(body: String, stored: String?, storedDay: LocalDate? = stored?.let { feedDay(it) }): Pair<Feed, LocalDate> {
        val feed = Parser.parseNetwork(body)
        val day = feedDay(body)
        if (storedDay != null && (day == null || day < storedDay)) error("stale feed ${day ?: "no date"} < $storedDay")
        require(feed.regions.isNotEmpty() && day != null) { "empty or undated feed" }
        return feed to day
    }

    fun frozen(day: LocalDate?, today: LocalDate = LocalDate.now(KYIV)): Boolean = day != null && day < today

    private fun storedDay(ctx: Context): LocalDate? = runCatching {
        file(ctx).bufferedReader().use { r -> CharArray(400).let { feedDay(String(it, 0, r.read(it).coerceAtLeast(0))) } }
    }.getOrNull()

    /** The stored feed is still dated yesterday or earlier: its pipeline stalled. */
    fun mainFrozen(ctx: Context): Boolean = frozen(storedDay(ctx))

    @Synchronized
    fun sync(ctx: Context): Boolean {
        val res = fetch(ctx)
        val main = loadMain(ctx)
        val isFrozen = mainFrozen(ctx)
        var volyn = false
        val volynThread = Thread { volyn = runCatching { Volyn.sync(ctx, main) }.getOrDefault(false) }.apply { start() }
        val backup = runCatching { Backup.refresh(ctx, main, isFrozen || res is Result.Failed) }
            .getOrElse {
                SourceHealth.record(ctx, "backup", false, "local", it.javaClass.simpleName)
                Backup.Refresh(false, false)
            }
        volynThread.join()
        if (backup.changed) merged = null
        if (res is Result.Updated || volyn || backup.changed) load(ctx)?.let { announce(ctx, it) }
        val dtekThread = Thread { runCatching { Dtek.syncAll(ctx) } }.apply { start() }
        Svitlobot.syncAll(ctx)
        dtekThread.join()
        Widget.updateAll(ctx)
        Live.refresh(ctx)
        Shortcuts.update(ctx)
        Previews.publish(ctx)
        Alarms.reschedule(ctx)
        return res !is Result.Failed || backup.covered
    }

    private fun announce(ctx: Context, feed: Feed) {
        val prefs = Prefs(ctx)
        val places = prefs.places
        val today = LocalDateTime.now(KYIV).toLocalDate()
        val multi = places.size > 1
        for (s in Schedules.followed(places)) {
            val region = feed.region(s.region) ?: continue
            if (Backup.fetchedAt(ctx, s.region, s.group) == 0L) continue
            val seen = prefs.seen(s.region, s.group)
            val wantChanges = s.places.any { it.notifyChanges }
            if (seen != null && wantChanges) {
                val changes = Diff.changes(seen, region, s.group, today)
                if (changes.isNotEmpty()) Notifier.scheduleChanged(ctx, s, region, changes, multi, seen)
            }
            val current = region.days(s.group).filter { it.date >= today }.associate { it.date to it.signature }
            prefs.setSeen(s.region, s.group, seen.orEmpty().filterKeys { it >= today } + current)
        }
        for (regionId in places.filter { it.configured && it.notifyChanges }.mapNotNull { it.region }.distinct()) {
            val region = feed.region(regionId) ?: continue
            if (Backup.fetchedAt(ctx, regionId) == 0L) continue
            if (region.emergency != prefs.emergencySeen(regionId)) Notifier.emergency(ctx, region, region.emergency)
            prefs.setEmergencySeen(regionId, region.emergency)
        }
    }

    /** After a place changes region/group, treat what is already published for it as seen. */
    fun reseed(ctx: Context, place: Place) {
        val prefs = Prefs(ctx)
        val region = load(ctx)?.region(place.region) ?: return
        val group = place.group ?: return
        val today = LocalDateTime.now(KYIV).toLocalDate()
        prefs.setEmergencySeen(region.id, region.emergency)
        // Always, not only on first use: a schedule picked again after a break would otherwise
        // compare against days seen back then and announce today's schedule as new.
        prefs.setSeen(region.id, group, region.days(group).filter { it.date >= today }.associate { it.date to it.signature })
    }
}
