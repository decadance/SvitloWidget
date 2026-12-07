package app.svitlograf.widget

/** The countdown pill: a label, then a live countdown to the next switch when one is known. */
class CountdownState(
    /** "Back at 14:30 · in ", or the idle text when no switch time is known. */
    val label: String,
    /**
     * The chronometer's base, [android.os.SystemClock.elapsedRealtime] at the switch; null: no
     * chronometer.
     */
    val endElapsed: Long?,
    /** The label's and the countdown's text size, sp: bigger on tall widgets. */
    val textSizeSp: Float,
    /** The chronometer's layout: its typeface. */
    val style: TimerStyle = TimerStyle.SEMIBOLD,
    /** The big countdown: [label] over a [BIG_TEXT_SP] number instead of the pill. */
    val big: Boolean = false,
) {
    companion object {
        /** The big countdown's number, sp. */
        const val BIG_TEXT_SP = 44f
    }
}
