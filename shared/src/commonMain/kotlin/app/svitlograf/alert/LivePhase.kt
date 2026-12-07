package app.svitlograf.alert

import app.svitlograf.model.Interval
import app.svitlograf.schedule.ScheduleCalculator
import kotlinx.datetime.LocalDateTime

/** Where the live countdown is: before an outage, counting to it, or in it, counting to its end. */
sealed interface LivePhase {
    val outage: Interval

    /** The moment the countdown runs to. */
    val target: LocalDateTime

    /** The outage starts within the lead time. */
    class Before(override val outage: Interval) : LivePhase {
        override val target: LocalDateTime get() = outage.start
    }

    /** The outage is under way. */
    class During(override val outage: Interval) : LivePhase {
        override val target: LocalDateTime get() = outage.end
    }

    /**
     * The numbers of the notification's progress track: the lead time, then the outage, and how
     * many minutes of both have passed.
     */
    class Progress(val leadMinutes: Int, val outageMinutes: Int, val elapsedMinutes: Int)

    /**
     * The track of a countdown with a [leadMinutes] lead time at [now]: [Progress.leadMinutes] +
     * [Progress.outageMinutes] minutes from the start of the lead time to the end of the outage.
     */
    fun progress(now: LocalDateTime, leadMinutes: Int): Progress {
        val startMs = ScheduleCalculator.epochMillis(outage.start)
        val endMs = ScheduleCalculator.epochMillis(outage.end)
        val trackStartMs = startMs - leadMinutes * MILLIS_PER_MINUTE

        val lead = ((startMs - trackStartMs) / MILLIS_PER_MINUTE).toInt().coerceAtLeast(1)
        val outageMinutes = ((endMs - startMs) / MILLIS_PER_MINUTE).toInt().coerceAtLeast(1)
        val elapsed = ((ScheduleCalculator.epochMillis(now) - trackStartMs) / MILLIS_PER_MINUTE)
            .toInt()
            .coerceIn(0, lead + outageMinutes)

        return Progress(lead, outageMinutes, elapsed)
    }

    companion object {
        private const val MILLIS_PER_MINUTE = 60_000L

        /**
         * The phase at [now] for the first outage that is under way, else the next one when it
         * starts within [leadMinutes]; null when there is nothing to count down to.
         */
        fun of(outages: List<Interval>, now: LocalDateTime, leadMinutes: Int): LivePhase? {
            outages
                .firstOrNull { it.start <= now && now < it.end }
                ?.let { return During(it) }

            val next = outages.firstOrNull { it.start > now } ?: return null
            val withinLead =
                ScheduleCalculator.millisBetween(now, next.start) <= leadMinutes * MILLIS_PER_MINUTE

            return if (withinLead) Before(next) else null
        }
    }
}
