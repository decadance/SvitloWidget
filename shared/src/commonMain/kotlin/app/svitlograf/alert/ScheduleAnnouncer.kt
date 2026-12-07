package app.svitlograf.alert

import app.svitlograf.model.Feed
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Place
import app.svitlograf.schedule.ScheduleChangeDetector
import app.svitlograf.storage.PreferenceStorage
import kotlinx.datetime.LocalDate

/**
 * Works out what a fresh feed tells the user: new or changed schedules and emergency mode. It
 * remembers what it announced, so the platform only has to show the result.
 */
class ScheduleAnnouncer(private val prefs: PreferenceStorage) {
    /** Schedule changes first, then emergencies; the state they are compared with moves on. */
    fun announce(feed: Feed, today: LocalDate): List<Announcement> {
        val places = prefs.places
        val manyPlaces = places.size > 1

        val changes = FollowedSchedule.from(places).flatMap { schedule ->
            announceChanges(feed, schedule, today, manyPlaces)
        }

        return changes + announceEmergencies(feed, places)
    }

    private fun announceChanges(
        feed: Feed,
        schedule: FollowedSchedule,
        today: LocalDate,
        manyPlaces: Boolean,
    ): List<Announcement> {
        val region = feed.region(schedule.region) ?: return emptyList()
        val seen = prefs.seen(schedule.region, schedule.group)
        val wantsChanges = schedule.places.any { it.notifyChanges }

        val changes = if (seen != null && wantsChanges) {
            ScheduleChangeDetector.changes(seen, region, schedule.group, today)
        } else {
            emptyList()
        }

        val published = region.signaturesFrom(schedule.group, today)
        prefs.setSeen(
            schedule.region,
            schedule.group,
            seen.orEmpty().filterKeys { it >= today } + published,
        )

        return listOfNotNull(
            changes
                .takeIf { it.isNotEmpty() }
                ?.let { Announcement.ScheduleChanged(schedule, region, it, manyPlaces) },
        )
    }

    private fun announceEmergencies(feed: Feed, places: List<Place>): List<Announcement> {
        val regionIds = places
            .filter { it.configured && it.notifyChanges }
            .mapNotNull { it.region }
            .distinct()

        return buildList {
            for (regionId in regionIds) {
                val region = feed.region(regionId) ?: continue

                if (region.emergency != prefs.emergencySeen(regionId)) {
                    add(Announcement.Emergency(region, region.emergency))
                }
                prefs.setEmergencySeen(regionId, region.emergency)
            }
        }
    }
}
