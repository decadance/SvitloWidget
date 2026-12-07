package app.svitlograf.schedule

import app.svitlograf.model.Region
import app.svitlograf.model.ScheduleChange
import kotlinx.datetime.LocalDate

object ScheduleChangeDetector {
    /**
     * Compares against signatures already announced (not the previous fetch),
     * so a day that briefly vanishes from the feed and returns unchanged doesn't notify twice.
     */
    fun changes(
        seen: Map<LocalDate, String>,
        region: Region,
        group: String,
        today: LocalDate,
    ): List<ScheduleChange> =
        region.signaturesFrom(group, today).mapNotNull { (date, signature) ->
            when (seen[date]) {
                null -> ScheduleChange.NewDay(date)
                signature -> null
                else -> ScheduleChange.DayChanged(date)
            }
        }
}
