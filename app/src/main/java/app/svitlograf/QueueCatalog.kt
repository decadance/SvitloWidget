package app.svitlograf

import java.time.LocalDate

/** Selection metadata only. Never create a Feed, DaySlots or an outage state from this catalog.
 * The independent queue-ids.tsv fixture tracks the verified region and group IDs. */
internal object QueueCatalog {
    const val ODESA = "odeska-oblast"
    private const val CHERNIVTSI = "chernivetska-oblast"

    data class Region(val id: String, val uk: String, val en: String) {
        fun name(lang: String) = if (lang == "uk") uk else en
    }

    private val known = (Backup.SOURCES.map { Region(it.id, it.uk, it.en) } + listOf(
        Region(Volyn.ID, "Волинська область", "Volyn Oblast"),
        Region(CHERNIVTSI, "Чернівецька область", "Chernivtsi Region"),
    )).associateBy { it.id }

    private val pairs = (1..6).flatMap { listOf("$it.1", "$it.2") }
    private val kyiv = (1..60).map { "$it.1" }
    private val dnem = (1..18).map { "$it.1" }
    private val chernivtsi = (1..12).map { it.toString() }

    // A new source needs its own verified IDs. Do not assume the most common numbering.
    private fun verified(id: String): List<String> = when (id) {
        "kyiv" -> kyiv
        "dnipropetrovska-oblast", "dnipro-dnem" -> dnem
        CHERNIVTSI -> chernivtsi
        Volyn.ID -> Volyn.GROUPS
        "kiivska-oblast", ODESA, "dnipro-cek", "lvivska-oblast", "poltavska-oblast",
        "cherkaska-oblast", "chernihivska-oblast", "kharkivska-oblast", "khmelnytska-oblast",
        "ivano-frankivska-oblast", "rivnenska-oblast", "ternopilska-oblast", "zakarpatska-oblast",
        "zaporizka-oblast", "zhytomyrska-oblast", "vinnitska-oblast" -> pairs
        else -> emptyList()
    }

    fun regions(feed: Feed?, selected: String? = null): List<Region> {
        val result = known.toMutableMap()
        for (r in feed?.regions.orEmpty()) {
            if (r.id !in result) result[r.id] = Region(r.id, r.nameUk, r.nameEn)
        }
        if (selected != null && selected !in result) result[selected] = Region(selected, selected, selected)
        return result.values.toList()
    }

    fun name(feed: Feed?, id: String?, lang: String): String? =
        known[id]?.name(lang) ?: feed?.region(id)?.name(lang) ?: id

    fun groups(feed: Feed?, region: String?, selected: String? = null): List<String> {
        if (region == null) return emptyList()
        val ids = verified(region)
        val published = feed?.region(region)?.sortedGroups.orEmpty()
        if ((selected == null || selected in ids) && published.all { it in ids }) return ids
        return (ids + published + listOfNotNull(selected)).distinct().sortedWith(GroupOrder)
    }

    fun missingSchedule(feed: Feed?, place: Place, today: LocalDate): Boolean {
        val region = feed?.region(place.region)
        val group = place.group
        return place.region != null && if (group == null)
            region?.groups?.values?.none { days -> days.any { it.date == today } } != false
        else region?.days(group)?.none { it.date == today } != false
    }

    fun hint(feed: Feed?, place: Place, today: LocalDate = LocalDate.now(KYIV)): Int {
        val id = place.region ?: return R.string.group_hint
        val supported = groups(feed, id)
        return when {
            supported.isEmpty() || (place.group != null && place.group !in supported) -> R.string.group_unconfirmed
            missingSchedule(feed, place, today) -> R.string.group_catalog_hint
            else -> R.string.group_hint
        }
    }

    // Matches inferred from schedules are advisory. Preserve explicit and legacy choices.
    fun applyHint(place: Place, state: Svitlobot.State): Place {
        if (place.group != null || state.error != null || place.channel != state.name) return place
        val region = state.region ?: return place
        val group = state.group ?: return place
        if (place.region != null && place.region != region) return place
        if (group !in verified(region)) return place
        return place.copy(region = region, group = group)
    }
}
