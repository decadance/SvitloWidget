package app.svitlograf.widget.layout

import app.svitlograf.widget.timeline.TimelinePainter

/** What the widget shows at its current size; [WidgetLayoutPlanner] picks it. */
data class WidgetLayout(
    /** Tomorrow's timeline bar under today's. */
    val showTomorrow: Boolean,
    /** Hour labels inside the timeline bars. */
    val showBarLabels: Boolean,
    /** Hour scale under the timeline. */
    val showHourScale: Boolean,
    /** How many interval texts ("Today: …", "Tomorrow: …") are shown. */
    val intervalTextCount: Int,
    /** Rows of the upcoming outages list; 0 hides the list. */
    val upcomingRowCount: Int = 0,
    val barHeightDp: Float = TimelinePainter.BAR_HEIGHT_DP,
    val showTimeline: Boolean = true,
    /** The countdown pill; without it the next switch moves under the status. */
    val showCountdownPill: Boolean = true,
    /** Shorter countdown label for narrow widgets ("until 18:00 · 2:01:15"). */
    val shortCountdownLabel: Boolean = false,
    /** The emergency banner; without it a tiny widget shows a short note under the status. */
    val showEmergencyBanner: Boolean = true,
    /** Extra vertical padding per list row, dp. */
    val extraRowPaddingDp: Float = 0f,
    /** Bigger status and countdown for tall widgets. */
    val largeStatus: Boolean = false,
    val showRefreshButton: Boolean = true,
    val showBadge: Boolean = true,
    /** The countdown as a big number over a label, not the pill. */
    val bigCountdown: Boolean = false,
)
