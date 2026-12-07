package app.svitlograf.apple

import app.svitlograf.alert.LiveCountdownState
import app.svitlograf.alert.LivePlanner
import app.svitlograf.schedule.ScheduleCalculator

/** What the iOS Live Activities show and record, from the App Group storage. */
object AppleLive {
    /**
     * The countdowns to show at [nowMs], one per followed schedule. With [debug] the debug outage
     * replaces the real schedule.
     */
    fun countdowns(nowMs: Long, debug: Boolean): List<LiveCountdownState> {
        val prefs = AppGroup.prefs
        val now = ScheduleCalculator.fromEpochMillis(nowMs)
        val manyPlaces = prefs.places.size > 1
        val debugOutage = prefs.debugOutage.takeIf { debug }

        return LivePlanner
            .countdowns(prefs, AppGroup.feedStorage.load(), now, debugOutage)
            .map { LiveCountdownState.of(it, prefs.minutesBefore, manyPlaces) }
    }

    /** The user hid the outage that starts at [startMs]: it gets no countdown again. */
    fun dismiss(scheduleKey: String, startMs: Long) =
        AppGroup.prefs.setLiveDismissed(scheduleKey, startMs)

    /** The addresses whose Live Activity runs, for the debug card's "shown" line. */
    fun recordShown(placeIds: List<Int>) {
        AppGroup.prefs.liveNotificationIds = placeIds.toSet()
    }
}
