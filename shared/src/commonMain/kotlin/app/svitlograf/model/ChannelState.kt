package app.svitlograf.model

import kotlinx.datetime.LocalDateTime
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** What the last check of a SvitloBot channel found, stored per channel. */
data class ChannelState(
    val name: String,
    val title: String,
    /** Epoch milliseconds of the last successful read; 0: never read. */
    val checkedAt: Long,
    /** Whether the last power post says the power is on; null: no power post. */
    val on: Boolean?,
    /** When the last power post says the power switched, Kyiv time. */
    val since: LocalDateTime?,
    /** The group the channel's schedule matches. */
    val region: String?,
    val group: String?,
    /** All the groups whose schedule equals the channel's. */
    val candidates: List<GroupMatch>,
    val error: String?,
) {
    companion object {
        /** The [error] of a channel that has no power posts or schedule yet. */
        const val NO_POSTS = "no_posts"

        /** A fact older than this is not shown as current, milliseconds. */
        const val FRESH_MS = 60 * 60_000L

        /** A channel that could not be read even once. */
        fun failed(name: String, error: String) = ChannelState(
            name = name,
            title = name,
            checkedAt = 0,
            on = null,
            since = null,
            region = null,
            group = null,
            candidates = emptyList(),
            error = error,
        )

        /** The stored state, or null when [raw] is missing or unreadable. */
        fun fromJson(raw: String?): ChannelState? = runCatching {
            val json = Json.parseToJsonElement(raw ?: return null).jsonObject

            ChannelState(
                name = json.getValue("name").jsonPrimitive.content,
                title = json.string("title").orEmpty(),
                checkedAt = (json["checkedAt"] as? JsonPrimitive)?.longOrNull ?: 0,
                on = (json["on"] as? JsonPrimitive)?.booleanOrNull,
                since = json.string("since")?.takeIf { it.isNotEmpty() }?.let(LocalDateTime::parse),
                region = json.string("region")?.takeIf { it.isNotEmpty() },
                group = json.string("group")?.takeIf { it.isNotEmpty() },
                candidates = candidates(json.string("candidates").orEmpty()),
                error = json.string("error")?.takeIf { it.isNotEmpty() },
            )
        }.getOrNull()

        private const val CANDIDATE_SEPARATOR = ','
        private const val REGION_GROUP_SEPARATOR = '|'

        private fun JsonObject.string(key: String): String? =
            (this[key] as? JsonPrimitive)?.contentOrNull

        private fun candidates(raw: String): List<GroupMatch> = raw
            .split(CANDIDATE_SEPARATOR)
            .filter { it.isNotBlank() }
            .map { candidate ->
                GroupMatch(
                    region = candidate.substringBefore(REGION_GROUP_SEPARATOR),
                    group = candidate.substringAfter(REGION_GROUP_SEPARATOR),
                )
            }
    }

    /** The group the channel's schedule matches; null when it isn't known. */
    val match: GroupMatch?
        get() = if (region != null && group != null) GroupMatch(region, group) else null

    /** Whether the fact is fresh enough to show as current at [nowMs]. */
    fun isCurrent(nowMs: Long): Boolean =
        on != null && since != null && nowMs - checkedAt < FRESH_MS

    /** The stored form: JSON null for what is unknown. */
    fun toJson(): String = buildJsonObject {
        put("name", name)
        put("title", title)
        put("checkedAt", checkedAt)
        put("on", on)
        put("since", since?.toString())
        put("region", region)
        put("group", group)
        put(
            "candidates",
            candidates.joinToString(CANDIDATE_SEPARATOR.toString()) { candidate ->
                "${candidate.region}$REGION_GROUP_SEPARATOR${candidate.group}"
            },
        )
        put("error", error)
    }.toString()
}
