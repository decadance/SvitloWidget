package app.svitlograf.alert

import app.svitlograf.model.Feed
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Interval
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import kotlinx.datetime.LocalDateTime

/** Which followed schedules have a live countdown to show now; the platform draws it. */
object LivePlanner {
    /** A schedule with its countdown. */
    class Countdown(val schedule: FollowedSchedule, val phase: LivePhase)

    /**
     * The countdowns to show at [now]: none unless the live countdown is on. A schedule counts
     * down only when its outage is within the reminder lead time or under way, its region isn't
     * in emergency mode and the user didn't hide that outage. A [debugOutage] replaces the real
     * schedule, emergency mode included.
     */
    fun countdowns(
        prefs: PreferenceStorage,
        feed: Feed?,
        now: LocalDateTime,
        debugOutage: Interval?,
    ): List<Countdown> {
        if (!prefs.liveCountdown) return emptyList()

        return FollowedSchedule
            .from(prefs.places) { it.notifyBefore }
            .mapNotNull { schedule -> countdownFor(prefs, feed, schedule, now, debugOutage) }
    }

    private fun countdownFor(
        prefs: PreferenceStorage,
        feed: Feed?,
        schedule: FollowedSchedule,
        now: LocalDateTime,
        debugOutage: Interval?,
    ): Countdown? {
        val region = feed?.region(schedule.region) ?: return null
        if (region.emergency && debugOutage == null) return null

        val outages = debugOutage?.let(::listOf)
            ?: ScheduleCalculator.intervals(region.days(schedule.group))
        val phase = LivePhase.of(outages, now, prefs.minutesBefore) ?: return null

        val dismissed = prefs.liveDismissed(schedule.key)
        if (dismissed == ScheduleCalculator.epochMillis(phase.outage.start)) return null

        return Countdown(schedule, phase)
    }
}
