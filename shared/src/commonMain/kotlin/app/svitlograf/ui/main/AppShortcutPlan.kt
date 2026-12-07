package app.svitlograf.ui.main

import app.svitlograf.model.Feed
import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.schedule.ScheduleFormatter
import kotlinx.datetime.LocalDateTime

/**
 * The app icon's shortcut menu: each configured address with its state, then Refresh and the
 * map. Both platforms build their menu from it.
 */
object AppShortcutPlan {
    /** The most entries the menu holds. */
    const val MAX_SHORTCUTS = 4

    /** Refresh and the map always take a slot each; the addresses share the rest. */
    private const val FIXED_SHORTCUTS = 2

    /** An address's entry: its [power] now and [until] the next switch ("14:00"), if any. */
    class Address(val place: Place, val power: Power, val until: String?)

    /** The addresses that fit in [slots] entries, at least one. */
    fun addresses(
        places: List<Place>,
        feed: Feed?,
        now: LocalDateTime,
        slots: Int = MAX_SHORTCUTS,
    ): List<Address> =
        places
            .filter { it.configured }
            .take((slots - FIXED_SHORTCUTS).coerceAtLeast(1))
            .map { place ->
                val snapshot = PowerSnapshot.build(feed?.region(place.region), place.group, now)

                Address(
                    place = place,
                    power = snapshot.power,
                    until = snapshot.nextChange?.let { ScheduleFormatter.time(it, now.date) },
                )
            }
}
