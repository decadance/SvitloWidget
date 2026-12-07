package app.svitlograf.widget.timeline

/**
 * How the timeline is laid out: bitmap width, screen density and which optional parts are
 * visible.
 */
class TimelineStyle(
    val widthPx: Int,
    val density: Float,
    val showTomorrow: Boolean,
    val showBarLabels: Boolean,
    val showHourScale: Boolean,
    val barHeightDp: Float = TimelinePainter.BAR_HEIGHT_DP,
)
