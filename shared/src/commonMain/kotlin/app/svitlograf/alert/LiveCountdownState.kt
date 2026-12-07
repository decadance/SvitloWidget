package app.svitlograf.alert

import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter

/**
 * One live countdown as plain values, for a platform whose system draws it (iOS Live
 * Activities): the schedule it belongs to, the outage and the texts' times.
 */
data class LiveCountdownState(
    /** The followed schedule's key; one countdown each. */
    val scheduleKey: String,
    /** The address a tap opens: the schedule's first one. */
    val placeId: Int,
    val label: ScheduleLabel,
    /** The outage hasn't started: counting down to it, else to its end. */
    val before: Boolean,
    /** The outage, epoch ms. */
    val startMs: Long,
    val endMs: Long,
    /** The outage's times as the notifications write them: "14:00", "24:00" at midnight. */
    val startTime: String,
    val endTime: String,
    /** Where the progress track begins: the start of the reminder lead time, epoch ms. */
    val trackStartMs: Long,
) {
    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L

        /** The countdown [countdown] draws; [leadMinutes] is the reminder lead time. */
        fun of(
            countdown: LivePlanner.Countdown,
            leadMinutes: Int,
            manyPlaces: Boolean,
        ): LiveCountdownState {
            val schedule = countdown.schedule
            val outage = countdown.phase.outage
            val day = outage.start.date
            val startMs = ScheduleCalculator.epochMillis(outage.start)

            return LiveCountdownState(
                scheduleKey = schedule.key,
                placeId = schedule.firstPlaceId,
                label = ScheduleLabel(schedule.group, schedule.places, manyPlaces),
                before = countdown.phase is LivePhase.Before,
                startMs = startMs,
                endMs = ScheduleCalculator.epochMillis(outage.end),
                startTime = ScheduleFormatter.time(outage.start, day),
                endTime = ScheduleFormatter.time(outage.end, day),
                trackStartMs = startMs - leadMinutes * MILLIS_PER_MINUTE,
            )
        }
    }
}
