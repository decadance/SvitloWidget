package app.svitlograf.widget.layout

/**
 * What there is to show: [intervalLines] holds the screen lines each interval text ("Today: …",
 * "Tomorrow: …") takes, [alertLines] the emergency banner's (0 without one), [upcomingCount] the
 * number of upcoming outages. With [bigCountdown] the countdown is a label over a big number, not
 * the pill, which is taller and lets the list shrink to one row.
 */
data class WidgetContent(
    val intervalLines: List<Int>,
    val alertLines: Int,
    val upcomingCount: Int,
    val bigCountdown: Boolean = false,
)
