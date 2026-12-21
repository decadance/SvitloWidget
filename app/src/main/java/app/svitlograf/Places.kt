package app.svitlograf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** One address the user follows: a region + outage group, shown by one or more widgets. */
data class Place(
    val id: Int,
    val name: String,
    val region: String?,
    val group: String?,
    val notifyChanges: Boolean = true,
    val notifyBefore: Boolean = true,
    /** Public SvitloBot channel (t.me name) that shows the actual power state here. */
    val channel: String? = null,
    /** Exact address on a DTEK site, for emergency outages. */
    val address: Dtek.Address? = null,
    val notifyOn: Boolean = false,
    val notifyOff: Boolean = false,
) {
    val configured: Boolean get() = region != null && group != null

    /** Places sharing region and group get one set of notifications and reminders. */
    val scheduleKey: String? get() = if (configured) "${region}_$group" else null

    fun displayName(ctx: Context): String = name.ifBlank { ctx.getString(R.string.place_default, id) }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("region", region ?: JSONObject.NULL)
        .put("group", group ?: JSONObject.NULL)
        .put("notifyChanges", notifyChanges)
        .put("notifyBefore", notifyBefore)
        .put("notifyOn", notifyOn)
        .put("notifyOff", notifyOff)
        .put("channel", channel ?: JSONObject.NULL)
        .put("address", address?.toJson() ?: JSONObject.NULL)

    companion object {
        const val MAX = 6

        fun fromJson(o: JSONObject) = Place(
            id = o.getInt("id"),
            name = o.optString("name", ""),
            region = o.optString("region").takeIf { !o.isNull("region") && it.isNotEmpty() },
            group = o.optString("group").takeIf { !o.isNull("group") && it.isNotEmpty() },
            notifyChanges = o.optBoolean("notifyChanges", true),
            notifyBefore = o.optBoolean("notifyBefore", true),
            notifyOn = o.optBoolean("notifyOn"),
            notifyOff = o.optBoolean("notifyOff"),
            channel = o.optString("channel").takeIf { !o.isNull("channel") && it.isNotEmpty() },
            address = o.optJSONObject("address")?.let { Dtek.Address.fromJson(it) },
        )

        fun listToJson(list: List<Place>): String = JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(raw: String?): List<Place> = runCatching {
            val a = JSONArray(raw ?: return emptyList())
            (0 until a.length()).map { fromJson(a.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }
}

/** Groups configured places by schedule, keeping only those that want a given kind of alert. */
object Schedules {
    class Followed(val key: String, val region: String, val group: String, val places: List<Place>) {
        fun matching(ctx: Context, expected: Power): Followed? {
            val matching = places.filter { !Facts.of(ctx, it, expected, true).offSchedule }
            return if (matching.isEmpty()) null else Followed(key, region, group, matching)
        }
    }

    fun followed(places: List<Place>, filter: (Place) -> Boolean = { true }): List<Followed> =
        places.filter { it.configured && filter(it) }
            .groupBy { it.scheduleKey!! }
            .map { (key, ps) -> Followed(key, ps.first().region!!, ps.first().group!!, ps) }
}
