package app.svitlograf.ui

import app.svitlograf.schedule.ScheduleCalculator
import kotlinx.datetime.LocalDateTime

object UiClock {
    /** Tests pin the schedule clock for deterministic renders. */
    var fixed: LocalDateTime? = null

    fun now(): LocalDateTime = fixed ?: ScheduleCalculator.now()
}
