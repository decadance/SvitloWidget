package app.svitlograf.schedule

import app.svitlograf.model.DaySlots
import app.svitlograf.model.Feed
import app.svitlograf.model.Region
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.format.char
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject

/**
 * Parses the source feed: `regions[].schedule[group][date]["HH:MM"]`, where 1 means power on.
 * Lenient like the feed's history: missing or oddly typed fields fall back to defaults and only a
 * feed without `regions` is rejected with an [IllegalArgumentException].
 */
object FeedParser {
    fun parse(json: String): Feed {
        val root = Json.parseToJsonElement(json).jsonObject
        val regions = requireNotNull(root["regions"] as? JsonArray) { "no regions" }

        return Feed(regions.map { parseRegion(it.jsonObject) })
    }

    private const val POWER_ON = 1
    private const val SECONDS_PER_MINUTE = 60

    private val SLOT_KEY_FORMAT = LocalTime.Format {
        hour()
        char(':')
        minute()
    }

    /** "00:00", "00:30" … "23:30": the feed's key for each slot. */
    private val slotKeys = Array(DaySlots.SLOTS) { slot ->
        val start = LocalTime.fromSecondOfDay(slot * DaySlots.SLOT_MINUTES * SECONDS_PER_MINUTE)

        SLOT_KEY_FORMAT.format(start)
    }

    private fun parseRegion(json: JsonObject): Region {
        val id = json.string("cpu").orEmpty()
        val schedule = json["schedule"] as? JsonObject ?: JsonObject(emptyMap())
        val groups = schedule
            .mapNotNull { (group, days) -> (days as? JsonObject)?.let { group to parseDays(it) } }
            .toMap()

        return Region(
            id = id,
            nameUk = json.string("name_ua") ?: id,
            nameEn = json.string("name_en") ?: id,
            emergency = (json["emergency"] as? JsonPrimitive)?.booleanOrNull ?: false,
            groups = groups,
        )
    }

    private fun parseDays(byDate: JsonObject): List<DaySlots> =
        byDate
            .mapNotNull { (key, value) ->
                val date = runCatching { LocalDate.parse(key) }.getOrNull()
                val slots = value as? JsonObject

                if (date == null || slots == null) null
                else DaySlots(date, BooleanArray(DaySlots.SLOTS) { isOff(slots[slotKeys[it]]) })
            }
            .sortedBy { it.date }

    /** Anything that isn't the number 1 (a missing slot, `null`, an object) counts as power on. */
    private fun isOff(slot: JsonElement?): Boolean {
        val primitive = slot as? JsonPrimitive
        val value = primitive?.let { it.intOrNull ?: it.doubleOrNull?.toInt() } ?: POWER_ON

        return value != POWER_ON
    }

    private fun JsonObject.string(key: String): String? =
        (this[key] as? JsonPrimitive)?.contentOrNull
}
