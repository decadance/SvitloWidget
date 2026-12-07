package app.svitlograf.alert

import app.svitlograf.model.Feed
import app.svitlograf.model.FollowedSchedule
import app.svitlograf.model.Interval
import app.svitlograf.model.Place
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import app.svitlograf.storage.PreferenceStorage
import kotlinx.datetime.LocalDateTime

/** Which outages get a reminder, and when; the platform delivers it. */
object ReminderPlanner {
    /** An outage of a followed schedule that a reminder is about. */
    class Outage(val schedule: FollowedSchedule, val interval: Interval)

    /** The next outage start to remind about; none while the region is in emergency mode. */
    fun nextOutageStart(
        feed: Feed?,
        schedule: FollowedSchedule,
        now: LocalDateTime,
    ): LocalDateTime? {
        val region = feed?.region(schedule.region)?.takeIf { !it.emergency } ?: return null

        return ScheduleCalculator
            .intervals(region.days(schedule.group))
            .firstOrNull { it.start > now }
            ?.start
    }

    /** The reminded outage, if it is still in the current schedule. */
    fun findOutage(
        places: List<Place>,
        feed: Feed?,
        scheduleKey: String,
        startMs: Long,
    ): Outage? {
        val schedule = FollowedSchedule
            .from(places) { it.notifyBefore }
            .firstOrNull { it.key == scheduleKey }
            ?: return null
        val region = feed?.region(schedule.region) ?: return null
        val interval = ScheduleCalculator
            .intervals(region.days(schedule.group))
            .firstOrNull { ScheduleCalculator.epochMillis(it.start) == startMs }

        return interval?.let { Outage(schedule, it) }
    }

    /**
     * Minutes left until [start], counting the minute in progress, capped at [leadMinutes] in case
     * the reminder fired early.
     */
    fun minutesLeft(now: LocalDateTime, start: LocalDateTime, leadMinutes: Int): Long {
        val millisLeft = ScheduleCalculator.millisBetween(now, start)
        val wholeMinutes = (millisLeft / MILLIS_PER_MINUTE).coerceAtLeast(0)

        return (wholeMinutes + 1).coerceAtMost(leadMinutes.toLong())
    }

    /**
     * iOS pre-schedules reminders: every outage ahead of the followed schedules with "notify
     * before", reminded [PreferenceStorage.minutesBefore] minutes earlier, the soonest [limit] of
     * them. Unlike Android's alarms, a reminder that is already due is left out: iOS can't tell
     * when a notification was shown, so a late one would be scheduled again at every sync. An
     * outage that was reminded about already is left out too.
     */
    fun upcoming(
        prefs: PreferenceStorage,
        feed: Feed?,
        now: LocalDateTime,
        limit: Int,
    ): List<PlannedReminder> {
        val places = prefs.places
        val nowMs = ScheduleCalculator.epochMillis(now)

        return FollowedSchedule
            .from(places) { it.notifyBefore }
            .flatMap { schedule -> remindersFor(prefs, feed, schedule, now, places.size > 1) }
            .filter { it.fireAtMs > nowMs }
            .sortedBy { it.fireAtMs }
            .take(limit)
    }

    private const val MILLIS_PER_MINUTE = 60_000L

    private fun remindersFor(
        prefs: PreferenceStorage,
        feed: Feed?,
        schedule: FollowedSchedule,
        now: LocalDateTime,
        manyPlaces: Boolean,
    ): List<PlannedReminder> {
        val region = feed?.region(schedule.region)?.takeIf { !it.emergency } ?: return emptyList()
        val reminded = prefs.lastReminded(schedule.key)

        return ScheduleCalculator
            .intervals(region.days(schedule.group))
            .filter { it.start > now && ScheduleCalculator.epochMillis(it.start) != reminded }
            .map { plan(schedule, it, prefs.minutesBefore, manyPlaces) }
    }

    private fun plan(
        schedule: FollowedSchedule,
        outage: Interval,
        leadMinutes: Int,
        manyPlaces: Boolean,
    ): PlannedReminder {
        val startMs = ScheduleCalculator.epochMillis(outage.start)
        val remindAtMs = startMs - leadMinutes * MILLIS_PER_MINUTE
        val remindAt = ScheduleCalculator.fromEpochMillis(remindAtMs)
        val day = outage.start.date

        return PlannedReminder(
            id = "remind_${schedule.key}_$startMs",
            fireAtMs = remindAtMs,
            minutesLeft = minutesLeft(remindAt, outage.start, leadMinutes).toInt(),
            start = ScheduleFormatter.time(outage.start, day),
            end = ScheduleFormatter.time(outage.end, day),
            label = ScheduleLabel(schedule.group, schedule.places, manyPlaces),
            placeId = schedule.firstPlaceId,
        )
    }
}
