package app.svitlograf.alert

import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Region
import app.svitlograf.model.ScheduleChange
import app.svitlograf.schedule.ScheduleFormatter
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.number
import kotlinx.datetime.plus

/** Something a fresh feed brought that the user is told about. */
sealed interface Announcement {
    /** A followed schedule has new days or days that changed. */
    class ScheduleChanged(
        val schedule: FollowedSchedule,
        val region: Region,
        val changes: List<ScheduleChange>,
        val manyPlaces: Boolean,
    ) : Announcement {
        val label: ScheduleLabel
            get() = ScheduleLabel(schedule.group, schedule.places, manyPlaces)

        /** Only new days ("New schedule"), none changed ("Schedule changed"). */
        val onlyNewDays: Boolean
            get() = changes.all { it is ScheduleChange.NewDay }

        /** Notifications are keyed and opened by the schedule's first place. */
        val placeId: Int
            get() = schedule.firstPlaceId

        /** One line per change, with the day's outages as they are published now. */
        fun days(today: LocalDate): List<AnnouncedDay> {
            val published = region.days(schedule.group).associateBy { it.date }

            return changes.map { change ->
                AnnouncedDay(
                    changed = change is ScheduleChange.DayChanged,
                    year = change.date.year,
                    month = change.date.month.number,
                    dayOfMonth = change.date.day,
                    relative = relativeDay(change.date, today),
                    outages = published[change.date]?.let(ScheduleFormatter::formatDay),
                )
            }
        }

        private fun relativeDay(date: LocalDate, today: LocalDate): RelativeDay = when (date) {
            today -> RelativeDay.TODAY
            today.plus(1, DateTimeUnit.DAY) -> RelativeDay.TOMORROW
            else -> RelativeDay.OTHER
        }
    }

    /** A region the user follows switched emergency outages on or off. */
    class Emergency(val region: Region, val on: Boolean) : Announcement
}

/** One day an announcement is about; the platform words it. */
class AnnouncedDay(
    /** The day was already published and changed; otherwise it is new. */
    val changed: Boolean,
    val year: Int,
    val month: Int,
    val dayOfMonth: Int,
    val relative: RelativeDay,
    /** "03:30–10:30, 14:00–18:00"; null: no outages, or the day is no longer published. */
    val outages: String?,
)

/** How a day relates to Kyiv's today. */
enum class RelativeDay { TODAY, TOMORROW, OTHER }
