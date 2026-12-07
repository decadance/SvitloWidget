package app.svitlograf.widget.layout

import app.svitlograf.widget.timeline.TimelinePainter

/**
 * Picks what fits into the widget. Launchers only offer whole grid cells, so instead of fixed
 * tiers:
 * - tall: the upcoming outages as a list under the interval texts while they fit (tomorrow's
 *   goes first), and thicker bars with whatever is left;
 * - medium: parts are dropped one by one — tomorrow's interval text, the hour scale, the tomorrow
 *   bar, the bar labels and finally today's interval text;
 * - short: the timeline goes, then the countdown pill (the next switch moves under the status);
 * - narrow: a shorter countdown label ("until 18:00 · 2:01:15").
 */
object WidgetLayoutPlanner {
    fun choose(size: WidgetSize, content: WidgetContent): WidgetLayout {
        val heights = Heights(size.fontScale, content.bigCountdown)
        val belowHeader = size.contentHeightDp - heights.header
        val alert = heights.alert(content.alertLines)

        val body = when {
            belowHeader < heights.pill -> statusOnly
            // A tiny widget swaps the emergency banner for a short note under the status.
            belowHeader < heights.pill + alert -> statusAndPill
            else -> timelineLayout(
                belowHeader - heights.pill - alert - TIMELINE_MARGIN,
                heights,
                content,
            )
        }

        return body.copy(
            shortCountdownLabel = size.contentWidthDp < FULL_COUNTDOWN_WIDTH * heights.fontScale,
            showRefreshButton = size.widthDp >= MIN_REFRESH_WIDTH,
            showBadge = size.widthDp >= MIN_BADGE_WIDTH,
            bigCountdown = content.bigCountdown,
        )
    }

    // Widths and margins in dp.
    private const val TIMELINE_MARGIN = 10f
    private const val LIST_TITLE_MARGIN = 12f
    private const val LIST_MARGIN = 6f
    private const val LIST_MARGINS = LIST_TITLE_MARGIN + LIST_MARGIN
    private const val MAX_BAR = 26f
    private const val MAX_ROW_EXTRA = 10f
    private const val MIN_REFRESH_WIDTH = 300
    private const val MIN_BADGE_WIDTH = 230
    /** "Back at 14:30 · in 1:48:55" needs this much width at normal font size. */
    private const val FULL_COUNTDOWN_WIDTH = 260f

    /** The list layout always shows both days' bars; spare height is shared between them. */
    private const val LIST_BARS = 2
    /** How many interval texts there are with only today's shown. */
    private const val TODAY_TEXT_COUNT = 1
    /** The list is shown only when it shows at least this many outages (or all of them). */
    private const val MIN_LIST_ROWS = 2

    private val withoutTimeline = WidgetLayout(
        showTomorrow = false,
        showBarLabels = false,
        showHourScale = false,
        intervalTextCount = 0,
        showTimeline = false,
    )
    private val statusAndPill = withoutTimeline.copy(showEmergencyBanner = false)
    private val statusOnly = statusAndPill.copy(showCountdownPill = false)

    /** [room]: height left for the timeline and what goes under it. */
    private fun timelineLayout(
        room: Float,
        heights: Heights,
        content: WidgetContent,
    ): WidgetLayout = when {
        room < TimelinePainter.heightDp(showTomorrow = false, showHourScale = false) ->
            withoutTimeline
        else -> listLayout(room, heights, content)
            ?: barsLayout(room, heights, content.intervalLines)
    }

    /**
     * Both bars with the upcoming outages under them, or null if too few of them fit. The interval
     * texts stay above the list while there is room: all of them, then today's only, then none.
     */
    private fun listLayout(room: Float, heights: Heights, content: WidgetContent): WidgetLayout? {
        val all = content.intervalLines.size

        return listOf(all, minOf(all, TODAY_TEXT_COUNT), 0)
            .distinct()
            .firstNotNullOfOrNull { shown -> listWithIntervals(room, heights, content, shown) }
    }

    private fun listWithIntervals(
        room: Float,
        heights: Heights,
        content: WidgetContent,
        intervalTexts: Int,
    ): WidgetLayout? {
        val upcomingCount = content.upcomingCount
        val listSpace = room -
            TimelinePainter.heightDp(showTomorrow = true, showHourScale = true) -
            heights.intervalTexts(content.intervalLines, intervalTexts) -
            LIST_MARGINS -
            heights.listTitle
        val listRows = minOf(upcomingCount, (listSpace / heights.listRow).toInt().coerceAtLeast(0))
        // The big countdown takes one row rather than leave the bottom empty.
        val minRows = if (content.bigCountdown) 1 else MIN_LIST_ROWS
        val fits = upcomingCount > 0 && listRows >= minOf(upcomingCount, minRows)

        return if (fits) {
            val spare = listSpace - listRows * heights.listRow

            spreadSpareSpace(spare, listRows, intervalTexts, heights)
        } else {
            null
        }
    }

    /**
     * Space left after the list goes, in turn, to thicker bars, roomier rows and a bigger status.
     */
    private fun spreadSpareSpace(
        spare: Float,
        listRows: Int,
        intervalTexts: Int,
        heights: Heights,
    ): WidgetLayout {
        val bar = (TimelinePainter.BAR_HEIGHT_DP + spare / LIST_BARS).coerceAtMost(MAX_BAR)
        val afterBars = spare - (bar - TimelinePainter.BAR_HEIGHT_DP) * LIST_BARS
        val rowExtra = (afterBars / listRows).coerceIn(0f, MAX_ROW_EXTRA)
        val afterRows = afterBars - rowExtra * listRows

        return WidgetLayout(
            showTomorrow = true,
            showBarLabels = true,
            showHourScale = true,
            intervalTextCount = intervalTexts,
            upcomingRowCount = listRows,
            barHeightDp = bar,
            extraRowPaddingDp = rowExtra,
            largeStatus = afterRows >= heights.largeStatus,
        )
    }

    /** The richest timeline and interval texts that fit, dropping one part at a time. */
    private fun barsLayout(room: Float, heights: Heights, intervalLines: List<Int>): WidgetLayout {
        val all = intervalLines.size
        val todayOnly = minOf(all, TODAY_TEXT_COUNT)

        val candidates = listOf(
            WidgetLayout(
                showTomorrow = true,
                showBarLabels = true,
                showHourScale = true,
                intervalTextCount = all,
            ),
            WidgetLayout(
                showTomorrow = true,
                showBarLabels = true,
                showHourScale = false,
                intervalTextCount = all,
            ),
            WidgetLayout(
                showTomorrow = true,
                showBarLabels = true,
                showHourScale = true,
                intervalTextCount = todayOnly,
            ),
            WidgetLayout(
                showTomorrow = true,
                showBarLabels = true,
                showHourScale = false,
                intervalTextCount = todayOnly,
            ),
            WidgetLayout(
                showTomorrow = false,
                showBarLabels = true,
                showHourScale = true,
                intervalTextCount = todayOnly,
            ),
            WidgetLayout(
                showTomorrow = false,
                showBarLabels = false,
                showHourScale = false,
                intervalTextCount = todayOnly,
            ),
            WidgetLayout(
                showTomorrow = false,
                showBarLabels = false,
                showHourScale = false,
                intervalTextCount = 0,
            ),
        )

        return candidates.firstOrNull { candidate ->
            val timeline = TimelinePainter.heightDp(candidate.showTomorrow, candidate.showHourScale)
            timeline + heights.intervalTexts(intervalLines, candidate.intervalTextCount) <= room
        } ?: candidates.last()
    }

    /**
     * View heights in dp, measured from the widget layouts with real fonts (see
     * WidgetLayoutPlannerTest). Text parts grow with the font scale: `*_TEXT` constants are their
     * height at scale 1.
     */
    private class Heights(systemFontScale: Float, bigCountdown: Boolean) {
        companion object {
            private const val MIN_FONT_SCALE = 0.85f
            private const val HEADER = 14f
            private const val HEADER_TEXT = 33f

            /** The refresh button's height: the header is never shorter. */
            private const val MIN_HEADER = 48f
            private const val PILL_MARGIN = 10f
            private const val PILL = 12f
            private const val PILL_TEXT = 21f

            /** The big countdown: its label and the 44sp number, at font scale 1. */
            private const val BIG_COUNTDOWN_TEXT = 77f
            private const val LINE_TEXT = 15.7f
            private const val LINE_SPACING = 2f
            private const val LINES_MARGIN = 6f
            private const val ALERT_MARGIN = 8f
            private const val LIST_TITLE_TEXT = 16.4f
            private const val LIST_ROW = 16f
            private const val LIST_ROW_TEXT = 19.4f
            /**
             * Large status (30sp instead of 22sp) and countdown (16sp instead of 14sp) cost this
             * much more height.
             */
            private const val LARGE_STATUS_EXTRA_TEXT = 13f
        }

        val fontScale = systemFontScale.coerceAtLeast(MIN_FONT_SCALE)
        val header = maxOf(MIN_HEADER, HEADER + HEADER_TEXT * fontScale)
        val pill = PILL_MARGIN + if (bigCountdown) {
            BIG_COUNTDOWN_TEXT * fontScale
        } else {
            PILL + PILL_TEXT * fontScale
        }
        val line = LINE_TEXT * fontScale + LINE_SPACING
        val listTitle = LIST_TITLE_TEXT * fontScale
        val listRow = LIST_ROW + LIST_ROW_TEXT * fontScale
        val largeStatus = LARGE_STATUS_EXTRA_TEXT * fontScale

        fun alert(lines: Int) = if (lines > 0) ALERT_MARGIN + lines * line else 0f

        /** The first [shown] interval texts, given the screen lines each one takes. */
        fun intervalTexts(lineCounts: List<Int>, shown: Int) =
            if (shown == 0) 0f else LINES_MARGIN + lineCounts.take(shown).sum() * line
    }
}
