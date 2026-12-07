package app.svitlograf.model

import kotlinx.datetime.LocalDate

sealed class ScheduleChange {
    abstract val date: LocalDate

    data class NewDay(override val date: LocalDate) : ScheduleChange()
    data class DayChanged(override val date: LocalDate) : ScheduleChange()
}
