package app.svitlograf.widget.timeline

import app.svitlograf.model.DaySlots
import kotlinx.datetime.LocalDateTime

/**
 * What the timeline shows: both days' slots (null when unknown), the current moment and the row
 * texts.
 */
class TimelineContent(
    val today: DaySlots?,
    val tomorrow: DaySlots?,
    val now: LocalDateTime,
    val todayLabel: String,
    val tomorrowLabel: String,
    val noScheduleLabel: String,
)
