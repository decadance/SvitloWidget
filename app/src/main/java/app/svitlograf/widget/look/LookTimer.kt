package app.svitlograf.widget.look

import app.svitlograf.widget.TimerStyle

/**
 * A look's countdown: the Chronometer's base ([android.os.SystemClock.elapsedRealtime] at the
 * switch), its fitted text size and layout. A null [endElapsed] means there is nothing to count
 * down to (idle, or the picker's demo): the look shows [LookTexts.time] or nothing instead.
 */
data class LookTimer(
    val endElapsed: Long?,
    val textSizeSp: Float,
    val style: TimerStyle,
)

/**
 * How a look fits its countdown: the text size runs from [maxSp] down to [minSp] (equal: fixed)
 * to fit the widget's width less [insetDp], and less the two-line text beside it when
 * [besideTwoLine].
 */
class TimerFit(
    val maxSp: Float,
    val minSp: Float,
    val style: TimerStyle,
    val insetDp: Float,
    val besideTwoLine: Boolean = false,
)
