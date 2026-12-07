package app.svitlograf.alert

/** A reminder an outage ahead is due, for a platform that has to schedule it in advance. */
data class PlannedReminder(
    /** Stable for the outage: `remind_<schedule key>_<outage start ms>`. */
    val id: String,
    /** When to show it, epoch ms. */
    val fireAtMs: Long,
    val minutesLeft: Int,
    /** "14:00", or "24:00" for midnight. */
    val start: String,
    val end: String,
    val label: ScheduleLabel,
    /** The place the reminder opens; the schedule's first one. */
    val placeId: Int,
)
