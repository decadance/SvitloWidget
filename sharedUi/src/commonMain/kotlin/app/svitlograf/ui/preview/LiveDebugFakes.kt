package app.svitlograf.ui.preview

import app.svitlograf.ui.component.LiveDebugState

/** The debug card's preview states. */
object LiveDebugFakes {
    /** A fake outage in use, the chip allowed. */
    val fakeOutage = LiveDebugState(
        fakeOutage = "14:02–14:07",
        shown = 1,
        chipAllowed = true,
        exactAlarmsMissing = false,
    )

    /** The real schedule, with the chip switched off and exact alarms missing. */
    val realSchedule = LiveDebugState(
        fakeOutage = null,
        shown = 0,
        chipAllowed = false,
        exactAlarmsMissing = true,
    )
}
