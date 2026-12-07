package app.svitlograf.ui.component

/** What the debug card (debug builds only) shows about the live countdown. */
data class LiveDebugState(
    /** The fake outage in use, "14:02–14:07"; null when the real schedule is used. */
    val fakeOutage: String?,
    /** How many live notifications are posted now. */
    val shown: Int,
    /** Whether the status bar chip is allowed; null where there is none. */
    val chipAllowed: Boolean?,
    /** Exact alarms are off, so the countdown can't tick on time. */
    val exactAlarmsMissing: Boolean,
)

/** A button of the debug card: a fake outage from [startInMinutes] to [endInMinutes] from now. */
enum class LiveDebugAction(val startInMinutes: Long, val endInMinutes: Long) {
    /** Starts in 2 minutes, lasts 5. */
    SOON(startInMinutes = 2, endInMinutes = 7),

    /** Under way, ends in 30 minutes. */
    NOW(startInMinutes = -1, endInMinutes = 30),

    /** Ends in 2 minutes. */
    ENDING(startInMinutes = -28, endInMinutes = 2),

    /** Back to the real schedule. */
    CLEAR(startInMinutes = 0, endInMinutes = 0),
}
