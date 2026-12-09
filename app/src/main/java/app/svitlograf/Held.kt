package app.svitlograf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * The feed drops a region whenever its scraper fails (e.g. all three DTEK oblasts at once).
 * Such a region keeps its last published schedule, with the time it was last seen, until it comes back.
 */
object Held {

    private fun file(ctx: Context) = File(ctx.filesDir, "held.json")

    fun stamp(ctx: Context): Long = file(ctx).let { if (it.exists()) it.lastModified() xor it.length() else 0L }

    @Volatile private var cache: Triple<Long, List<RegionData>, Map<String, Long>>? = null

    private fun read(ctx: Context): Triple<Long, List<RegionData>, Map<String, Long>>? {
        val s = stamp(ctx)
        if (s == 0L) return null
        cache?.takeIf { it.first == s }?.let { return it }
        return runCatching {
            val text = file(ctx).readText()
            val arr = JSONObject(text).getJSONArray("regions")
            val at = (0 until arr.length()).map { arr.getJSONObject(it) }.associate { it.optString("cpu") to it.optLong("held_at") }
            Triple(s, Parser.parse(text).regions, at)
        }.getOrNull()?.also { cache = it }
    }

    fun load(ctx: Context): List<RegionData> = read(ctx)?.second.orEmpty()

    /** When a held region was last seen in the feed; null when it is not held. */
    fun heldAt(ctx: Context, region: String?): Long? = region?.let { read(ctx)?.third?.get(it) }

    /** Held regions fill in only what the feed lacks. */
    fun merge(base: Feed?, held: List<RegionData>): Feed? {
        val extra = held.filter { base?.region(it.id) == null }
        return when {
            extra.isEmpty() -> base
            base == null -> Feed(extra)
            else -> Feed(base.regions + extra)
        }
    }

    /**
     * Regions held after a new feed arrives: those in the previous feed (seen at [oldAt]) or already held
     * that the new feed lacks.
     */
    fun next(old: JSONObject?, oldAt: Long, held: JSONObject?, new: JSONObject): JSONArray {
        val present = new.optJSONArray("regions").objects().map { it.optString("cpu") }.toSet()
        val out = linkedMapOf<String, JSONObject>()
        for (r in held?.optJSONArray("regions").objects()) out[r.optString("cpu")] = r
        if (oldAt > 0) for (r in old?.optJSONArray("regions").objects()) {
            val id = r.optString("cpu")
            if (id.isEmpty() || id == Volyn.ID) continue
            out[id] = JSONObject(r.toString()).put("held_at", oldAt)
        }
        val res = JSONArray()
        for ((id, r) in out) if (id !in present) res.put(r)
        return res
    }

    /** Called with the previous feed text before it is replaced by [newBody]. */
    fun update(ctx: Context, oldBody: String?, oldAt: Long, newBody: String) {
        val f = file(ctx)
        runCatching {
            val old = oldBody?.let { runCatching { JSONObject(it) }.getOrNull() }
            val held = if (f.exists()) runCatching { JSONObject(f.readText()) }.getOrNull() else null
            val res = next(old, oldAt, held, JSONObject(newBody))
            if (res.length() == 0) f.delete() else f.writeText(JSONObject().put("regions", res).toString())
        }
    }

    private fun JSONArray?.objects(): List<JSONObject> =
        if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
}
