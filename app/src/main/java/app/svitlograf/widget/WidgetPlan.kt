package app.svitlograf.widget

import android.content.Context
import android.text.StaticLayout
import android.text.TextPaint
import app.svitlograf.R
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.widget.layout.DeviceFont
import app.svitlograf.widget.layout.WidgetContent
import app.svitlograf.widget.layout.WidgetLayout
import app.svitlograf.widget.layout.WidgetLayoutPlanner
import app.svitlograf.widget.layout.WidgetSize
import app.svitlograf.widget.timeline.TimelineContent
import kotlinx.datetime.LocalDateTime

/**
 * One render worked out: the power state, the texts and rows to show, and the layout that fits
 * the widget.
 */
class WidgetPlan private constructor(
    private val data: WidgetData,
    private val snapshot: PowerSnapshot,
    val texts: WidgetTexts,
    val upcomingRows: List<UpcomingRow>,
    /** Widget width inside its padding, dp. */
    val contentWidthDp: Int,
    val layout: WidgetLayout,
) {
    companion object {
        /** Rows of the upcoming outages list at most: a Glance column shows only 10 children. */
        const val MAX_LIST_ROWS = 9

        /**
         * Text size of the interval lines and the emergency banner, sp; their wrapped lines are
         * counted at it.
         */
        const val LINE_TEXT_SP = 12.5f

        /**
         * [ctx] is already localized; [size] is the whole widget's, with the font scale. With
         * [bigCountdown] the countdown takes the big look's room.
         */
        fun create(
            ctx: Context,
            data: WidgetData,
            size: WidgetSize,
            bigCountdown: Boolean = false,
        ): WidgetPlan {
            val snapshot = PowerSnapshot.build(data.region, data.place?.group, data.now)
            val texts = WidgetTexts(ctx, data, snapshot)
            val upcomingRows = if (data.configured) {
                UpcomingRow.listFor(ctx, snapshot, data.now).take(MAX_LIST_ROWS)
            } else {
                emptyList()
            }

            val layout = WidgetLayoutPlanner.choose(
                size,
                content(ctx, size.contentWidthDp, texts, upcomingRows, bigCountdown),
            )

            return WidgetPlan(data, snapshot, texts, upcomingRows, size.contentWidthDp, layout)
        }

        /** What there is to show, with the screen lines each text takes at this width. */
        private fun content(
            ctx: Context,
            contentWidthDp: Int,
            texts: WidgetTexts,
            upcomingRows: List<UpcomingRow>,
            bigCountdown: Boolean,
        ): WidgetContent {
            val counter = TextLineCounter(ctx, contentWidthDp)

            return WidgetContent(
                intervalLines = texts.intervalLines.map(counter::lineCount),
                alertLines = texts.emergencyBanner?.let(counter::lineCount) ?: 0,
                upcomingCount = upcomingRows.size,
                bigCountdown = bigCountdown,
            )
        }
    }

    val configured: Boolean
        get() = data.configured

    /** The widget picker's demo: no live countdown. */
    val demo: Boolean
        get() = data.demo

    val power: Power
        get() = snapshot.power

    /** When the power switches next; null when there's no countdown to show. */
    val nextChange: LocalDateTime?
        get() = snapshot.nextChange.takeIf { configured && power != Power.UNKNOWN }

    /** An emergency is on for the schedule shown: the banner, or on a tiny widget a note. */
    val emergency: Boolean
        get() = texts.emergencyBanner != null

    /**
     * The countdown chronometer's base: [android.os.SystemClock.elapsedRealtime] at the [next]
     * switch.
     */
    fun countdownEnd(next: LocalDateTime): Long =
        data.elapsedNow + ScheduleCalculator.millisBetween(data.now, next)

    /**
     * Both days' slots and the current moment for the timeline, with its labels from the
     * localized [ctx].
     */
    fun timelineContent(ctx: Context) = TimelineContent(
        today = snapshot.today,
        tomorrow = snapshot.tomorrow,
        now = data.now,
        todayLabel = ctx.getString(R.string.today),
        tomorrowLabel = ctx.getString(R.string.tomorrow),
        noScheduleLabel = ctx.getString(R.string.no_schedule_yet),
    )

    /**
     * Narrow widgets wrap the interval text and the emergency banner; this counts the lines a text
     * really takes.
     */
    private class TextLineCounter(ctx: Context, contentWidthDp: Int) {
        fun lineCount(text: String): Int =
            StaticLayout.Builder
                .obtain(text, 0, text.length, paint, textWidthPx)
                .build()
                .lineCount

        private val density = ctx.resources.displayMetrics.density
        // `also`, not `apply`: inside `apply`, `density` would be TextPaint's own field.
        private val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).also {
            it.typeface = DeviceFont.typeface(ctx)
            it.textSize = LINE_TEXT_SP * density * ctx.resources.configuration.fontScale
        }
        private val textWidthPx = (contentWidthDp * density).toInt().coerceAtLeast(1)
    }
}
