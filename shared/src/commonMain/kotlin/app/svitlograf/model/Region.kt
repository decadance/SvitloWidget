package app.svitlograf.model

import kotlinx.datetime.LocalDate

class Region(
    val id: String,
    val nameUk: String,
    val nameEn: String,
    val emergency: Boolean,
    val groups: Map<String, List<DaySlots>>,
) {
    val sortedGroups: List<String> by lazy { groups.keys.sortedWith(GroupComparator) }

    fun days(group: String): List<DaySlots> = groups[group].orEmpty()

    /** Signatures of the group's days from [from] on, keyed by date. */
    fun signaturesFrom(group: String, from: LocalDate): Map<LocalDate, String> =
        days(group).filter { it.date >= from }.associate { it.date to it.signature }

    fun name(language: String) = if (language == "uk") nameUk else nameEn
}

/** The regions ordered by their [language] name, by the platform's collation rules. */
expect fun List<Region>.sortedByName(language: String): List<Region>
