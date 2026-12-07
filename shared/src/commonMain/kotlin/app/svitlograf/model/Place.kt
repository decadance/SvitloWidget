package app.svitlograf.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** One address the user follows: a region + outage group, shown by one or more widgets. */
data class Place(
    val id: Int,
    val name: String,
    val region: String?,
    val group: String?,
    val notifyChanges: Boolean = true,
    val notifyBefore: Boolean = true,
    /** Public SvitloBot channel (its t.me name) that shows the actual power state here. */
    val channel: String? = null,
) {
    companion object {
        const val MAX = 6

        /** Longest name the user can give a place, characters. */
        const val MAX_NAME_LENGTH = 24

        fun fromJson(json: JsonObject) = Place(
            id = json.getValue("id").jsonPrimitive.int,
            name = json.string("name").orEmpty(),
            region = json.string("region")?.takeIf { it.isNotEmpty() },
            group = json.string("group")?.takeIf { it.isNotEmpty() },
            notifyChanges = json.flag("notifyChanges"),
            notifyBefore = json.flag("notifyBefore"),
            channel = json.string("channel")?.takeIf { it.isNotEmpty() },
        )

        fun listToJson(places: List<Place>): String =
            buildJsonArray { places.forEach { add(it.toJson()) } }.toString()

        fun listFromJson(raw: String?): List<Place> = runCatching {
            val array = Json.parseToJsonElement(raw ?: return emptyList()).jsonArray

            array.map { fromJson(it.jsonObject) }
        }.getOrDefault(emptyList())

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull

        private fun JsonObject.flag(key: String): Boolean =
            (this[key] as? JsonPrimitive)?.booleanOrNull ?: true
    }

    val configured: Boolean get() = region != null && group != null

    /** Places sharing region and group get one set of notifications and reminders. */
    val scheduleKey: String? get() = if (configured) "${region}_$group" else null

    fun toJson(): JsonObject = buildJsonObject {
        put("id", id)
        put("name", name)
        put("region", region)
        put("group", group)
        put("notifyChanges", notifyChanges)
        put("notifyBefore", notifyBefore)
        put("channel", channel)
    }
}
