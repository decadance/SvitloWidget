package app.svitlograf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/**
 * The feed drops a region whenever its scraper fails (e.g. all three DTEK oblasts at once), and sometimes
 * drops only some groups or days of a region it still lists (tomorrow vanishes for hours, a group goes missing).
 * Whatever it drops keeps its last published schedule, with the time it was last seen, until it comes back.
 * A dropped region is held whole; days dropped from a listed region are held as a partial entry.
 */
object Held {

    class Entry(val region: RegionData, val at: Long, val partial: Boolean, val groupsAt: Map<String, Long>) {
        /** When the shown data for [group] was last seen; null when nothing of it is held. */
        fun at(group: String?): Long? = if (!partial) at else group?.let { groupsAt[it] }
    }

    private fun file(ctx: Context) = File(ctx.filesDir, "held.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    @Volatile private var cache: Pair<Long, Map<String, Entry>>? = null

    private fun read(ctx: Context): Map<String, Entry>? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.first == s }?.let { return it.second }
        return runCatching { parse(file(ctx).readText()) }.getOrNull()?.also { cache = s to it }
    }

    fun parse(text: String): Map<String, Entry> = Parser.parseHeld(text)

    fun load(ctx: Context): List<Entry> = read(ctx)?.values?.toList().orEmpty()

    /** When the held data shown for [region] / [group] was last seen in the feed; null when none of it is held. */
    fun heldAt(ctx: Context, region: String?, group: String? = null): Long? =
        region?.let { read(ctx)?.get(it)?.at(group) }

    /** Whether [region] is missing from the feed altogether (not just some of its days). */
    fun isWhole(ctx: Context, region: String?): Boolean = region?.let { read(ctx)?.get(it)?.partial == false } ?: false

    /** Held regions fill in what the feed lacks: whole regions, and days missing from listed ones. */
    fun merge(base: Feed?, held: List<Entry>): Feed? {
        if (held.isEmpty()) return base
        val byId = held.associateBy { it.region.id }
        var changed = false
        val out = base?.regions.orEmpty().map { r ->
            val h = byId[r.id]?.takeIf { it.partial } ?: return@map r
            changed = true
            val groups = (r.groups.keys + h.region.groups.keys).associateWith { g ->
                val own = r.days(g)
                val dates = own.map { it.date }.toSet()
                (own + h.region.days(g).filter { it.date !in dates }).sortedBy { it.date }
            }
            RegionData(r.id, r.nameUk, r.nameEn, r.emergency, groups)
        }
        val extra = held.filter { base?.region(it.region.id) == null }.map { it.region }
        return if (!changed && extra.isEmpty()) base else Feed(out + extra)
    }

    /**
     * What is held after a new feed arrives: regions from the previous feed (seen at [oldAt]) or already held
     * that the new feed lacks, and for regions it lists, the days from [today] on it lacks.
     */
    fun next(old: JSONObject?, oldAt: Long, held: JSONObject?, new: JSONObject, today: LocalDate): JSONArray {
        val present = new.optJSONArray("regions").objects().associateBy { it.optString("cpu") }
        val heldById = held?.optJSONArray("regions").objects().associateBy { it.optString("cpu") }
        val oldById = if (oldAt > 0) old?.optJSONArray("regions").objects()
            .associateBy { it.optString("cpu") }.filterKeys { it.isNotEmpty() && it != Volyn.ID } else emptyMap()
        val res = JSONArray()
        if (heldById.isEmpty() && oldById.isEmpty()) return res
        val dates = HashMap<String, LocalDate?>(8)
        for (id in (heldById.keys + oldById.keys).distinct()) {
            val h = heldById[id]
            val o = oldById[id]
            val n = present[id]
            if (n == null) {
                // Whole region missing: the previous feed's copy (with days held from it) or what was held before.
                val src = (o ?: h)!!
                val r = shallowCopyRegion(src)
                if (o != null) {
                    r.put("held_at", oldAt)
                    if (h != null) carry(h.optJSONObject("schedule"), r.optJSONObject("schedule"), null, today, dates).first
                        .let { s -> s.keys().forEach { g -> addDays(r, g, s.getJSONObject(g)) } }
                }
                r.remove("partial"); r.remove("groups_at")
                res.put(r)
                continue
            }
            // Listed region: hold the days it lacks. The previous feed's copy is newer than an earlier hold.
            val have = n.optJSONObject("schedule")
            val sched = JSONObject()
            val at = HashMap<String, Long>()
            if (o != null) carry(o.optJSONObject("schedule"), have, null, today, dates).let { (s, gs) ->
                s.keys().forEach { g -> sched.put(g, s.getJSONObject(g)) }
                gs.forEach { at[it] = oldAt }
            }
            if (h != null) {
                val ga = h.optJSONObject("groups_at")
                val base = h.optLong("held_at")
                carry(h.optJSONObject("schedule"), have, sched, today, dates).let { (s, gs) ->
                    s.keys().forEach { g -> mergeInto(sched, g, s.getJSONObject(g)) }
                    gs.forEach { g -> val t = ga?.optLong(g, base) ?: base; at[g] = minOf(at[g] ?: t, t) }
                }
            }
            if (sched.length() == 0) continue
            res.put(JSONObject()
                .put("cpu", id)
                .put("name_ua", n.optString("name_ua", id))
                .put("name_en", n.optString("name_en", id))
                .put("partial", true)
                .put("held_at", at.values.min())
                .put("groups_at", JSONObject(at as Map<*, *>))
                .put("schedule", sched))
        }
        return res
    }

    /** Copies region + schedule/group maps without mutating [src] or serializing/reparsing all slot objects. */
    private fun shallowCopyRegion(src: JSONObject): JSONObject {
        val copy = JSONObject()
        val keys = src.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k == "schedule") {
                val sched = src.optJSONObject(k)
                if (sched != null) {
                    val sCopy = JSONObject()
                    val gKeys = sched.keys()
                    while (gKeys.hasNext()) {
                        val g = gKeys.next()
                        val days = sched.optJSONObject(g)
                        if (days != null) {
                            val dCopy = JSONObject()
                            val dKeys = days.keys()
                            while (dKeys.hasNext()) { val d = dKeys.next(); dCopy.put(d, days.get(d)) }
                            sCopy.put(g, dCopy)
                        }
                    }
                    copy.put(k, sCopy)
                }
            } else {
                copy.put(k, src.get(k))
            }
        }
        return copy
    }

    /** Days from [today] on in [from] that neither [have] nor [extraHave] contains, and the groups they belong to. */
    private fun carry(
        from: JSONObject?, have: JSONObject?, extraHave: JSONObject?, today: LocalDate,
        dates: MutableMap<String, LocalDate?>,
    ): Pair<JSONObject, Set<String>> {
        val out = JSONObject()
        val groups = HashSet<String>()
        if (from == null) return out to groups
        val gKeys = from.keys()
        while (gKeys.hasNext()) {
            val g = gKeys.next()
            val days = from.optJSONObject(g) ?: continue
            val own = have?.optJSONObject(g)
            val extra = extraHave?.optJSONObject(g)
            var outGroup: JSONObject? = null
            val dKeys = days.keys()
            while (dKeys.hasNext()) {
                val d = dKeys.next()
                if (own?.has(d) == true || extra?.has(d) == true) continue
                val date = Parser.parseDateCached(d, dates) ?: continue
                if (date < today) continue
                val slots = days.optJSONObject(d) ?: continue
                (outGroup ?: JSONObject().also { outGroup = it; out.put(g, it) }).put(d, slots)
                groups.add(g)
            }
        }
        return out to groups
    }

    private fun mergeInto(sched: JSONObject, g: String, days: JSONObject) {
        val dst = sched.optJSONObject(g) ?: JSONObject().also { sched.put(g, it) }
        days.keys().forEach { d -> if (!dst.has(d)) dst.put(d, days.get(d)) }
    }

    private fun addDays(region: JSONObject, g: String, days: JSONObject) {
        val sched = region.optJSONObject("schedule") ?: JSONObject().also { region.put("schedule", it) }
        mergeInto(sched, g, days)
    }

    /** Called with the previous feed text before it is replaced by [newBody]. */
    fun update(ctx: Context, oldBody: String?, oldAt: Long, newBody: String, today: LocalDate = LocalDate.now(KYIV)) {
        val f = file(ctx)
        if (oldBody == null && !f.exists()) return
        runCatching {
            val old = oldBody?.let { runCatching { JSONObject(it) }.getOrNull() }
            val held = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrNull() else null
            val res = next(old, oldAt, held, JSONObject(newBody), today)
            if (res.length() == 0) f.delete() else {
                val tmp = File(ctx.filesDir, "held.json.tmp")
                tmp.writeText(JSONObject().put("regions", res).toString())
                tmp.replaceCache(f)
            }
            cache = null
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
