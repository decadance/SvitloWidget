package app.svitlograf.widget

/** The upcoming outages list of tall widgets. */
class UpcomingState(
    /** "Upcoming outages". */
    val title: String,
    /** At most [WidgetPlan.MAX_LIST_ROWS]. */
    val rows: List<UpcomingRow>,
    /** Each row's top and bottom padding, dp: grows with spare height. */
    val rowVerticalPaddingDp: Float,
)
