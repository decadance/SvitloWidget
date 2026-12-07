package app.svitlograf.widget

import android.content.Context
import android.os.Build
import app.svitlograf.R
import app.svitlograf.localization.withLanguage
import app.svitlograf.model.Power
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.widget.layout.DeviceFont
import app.svitlograf.widget.layout.WidgetSize
import app.svitlograf.widget.timeline.TimelineLayers
import app.svitlograf.widget.timeline.TimelinePainter
import app.svitlograf.widget.timeline.TimelineStyle
import kotlinx.datetime.LocalDateTime

/** Everything the widget shows at one size, as finished, localized data. */
class WidgetState(
    val header: WidgetHeaderState,
    /** The countdown pill; null: no pill. */
    val countdown: CountdownState?,
    /** The emergency banner; null: no banner. */
    val emergencyBanner: String?,
    /** The timeline's masks; null: no timeline (not configured, or the layout hides it). */
    val timeline: TimelineLayers?,
    /** The interval lines shown, one per line; null: hidden. */
    val intervals: String?,
    /** The upcoming outages list; null: no list (and no spacer above it). */
    val upcoming: UpcomingState?,
) {
    companion object {
        /**
         * Applies [WidgetData.language] to [context], plans the layout for a widget [widthDp] by
         * [heightDp] and builds the state. [sizeClass] is the widget's portrait size class, which
         * decides whether the big countdown is chosen; null: the size drawn. Asks no system
         * service, so previews can call it.
         */
        fun create(
            context: Context,
            data: WidgetData,
            widthDp: Int,
            heightDp: Int,
            sizeClass: WidgetSizeClass? = null,
        ): WidgetState {
            val ctx = context.withLanguage(data.language)
            // A launcher draws views without a font of their own in its font, which may be bigger.
            val fontScale = ctx.resources.configuration.fontScale * DeviceFont.scale(ctx)
            val size = WidgetSize(widthDp, heightDp, fontScale)
            val big = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                data.looks.look(sizeClass ?: WidgetSizeClass.of(widthDp, heightDp)) ==
                    WidgetLook.BIG_COUNTDOWN

            return Builder(ctx, WidgetPlan.create(ctx, data, size, big)).build()
        }

        private const val STATUS_SP = 22f
        private const val LARGE_STATUS_SP = 30f
        private const val COUNTDOWN_SP = 14f
        private const val BIG_LABEL_SP = 14f
        private const val LARGE_COUNTDOWN_SP = 16f

        /** A list row's top and bottom padding without spare height, dp. */
        private const val ROW_PADDING_DP = 6f
    }

    /** Picks each part of the state from a [plan] made with the localized [ctx]. */
    private class Builder(private val ctx: Context, private val plan: WidgetPlan) {
        fun build() = WidgetState(
            header = header(),
            countdown = countdown(),
            emergencyBanner = plan.texts.emergencyBanner.takeIf { layout.showEmergencyBanner },
            timeline = timeline(),
            intervals = intervals(),
            upcoming = upcoming(),
        )

        private val layout = plan.layout
        private val texts = plan.texts

        private fun header() = WidgetHeaderState(
            badge = badge(),
            status = ctx.getString(status()),
            statusSizeSp = if (layout.largeStatus) LARGE_STATUS_SP else STATUS_SP,
            fact = texts.fact()?.let { text -> FactState(text, texts.factMismatch) },
            subtitle = subtitle(),
            refreshDescription = ctx
                .getString(R.string.refresh)
                .takeIf { layout.showRefreshButton },
        )

        private fun badge(): BadgeState? {
            if (!layout.showBadge) return null

            val power = if (plan.configured) plan.power else Power.UNKNOWN
            val icon = if (power == Power.OFF) R.drawable.ic_bolt_off else R.drawable.ic_bolt

            return BadgeState(power, icon)
        }

        private fun status() = when {
            !plan.configured -> R.string.power_setup
            plan.power == Power.ON -> R.string.power_on
            plan.power == Power.OFF -> R.string.power_off
            else -> R.string.power_unknown
        }

        /**
         * With the pill the header names the address and fetch time; without it the next switch
         * (or the idle text) moves here. A tiny widget shows the emergency note instead.
         */
        private fun subtitle(): String {
            val next = plan.nextChange

            return when {
                plan.emergency && !layout.showEmergencyBanner ->
                    ctx.getString(R.string.notif_emergency_on)
                layout.showCountdownPill || !plan.configured -> texts.subtitle()
                next != null -> texts.nextChangeLine(next)
                else -> texts.idleText()
            }
        }

        private fun countdown(): CountdownState? {
            if (!layout.showCountdownPill) return null

            val next = plan.nextChange
            // The picker's demo has no clock to count down on: it names the switch time instead.
            val counted = next?.takeUnless { plan.demo }

            if (layout.bigCountdown) return bigCountdown(next, counted)

            return CountdownState(
                label = when {
                    counted != null -> texts.countdownLabel(counted, layout.shortCountdownLabel)
                    next != null -> texts.nextChangeLine(next)
                    else -> texts.idleText()
                },
                endElapsed = counted?.let(plan::countdownEnd),
                textSizeSp = if (layout.largeStatus) LARGE_COUNTDOWN_SP else COUNTDOWN_SP,
            )
        }

        /** A label naming the switch over a big number; the idle text alone without a switch. */
        private fun bigCountdown(next: LocalDateTime?, counted: LocalDateTime?) = CountdownState(
            label = next?.let(texts::nextChangeLine) ?: texts.idleText(),
            endElapsed = counted?.let(plan::countdownEnd),
            textSizeSp = BIG_LABEL_SP,
            style = TimerStyle.REGULAR,
            big = true,
        )

        private fun timeline(): TimelineLayers? {
            if (!plan.configured || !layout.showTimeline) return null

            val density = ctx.resources.displayMetrics.density
            val style = TimelineStyle(
                widthPx = (plan.contentWidthDp * density).toInt(),
                density = density,
                showTomorrow = layout.showTomorrow,
                showBarLabels = layout.showBarLabels,
                showHourScale = layout.showHourScale,
                barHeightDp = layout.barHeightDp,
            )

            return TimelinePainter(plan.timelineContent(ctx), style).paint()
        }

        private fun intervals(): String? {
            val lines = texts.intervalLines.take(layout.intervalTextCount)

            return lines.joinToString("\n").takeIf { plan.configured && lines.isNotEmpty() }
        }

        /** On tall widgets the upcoming outages fill the space under the timeline as a list. */
        private fun upcoming(): UpcomingState? {
            val rows = plan.upcomingRows.take(layout.upcomingRowCount)
            if (!plan.configured || rows.isEmpty()) return null

            return UpcomingState(
                title = ctx.getString(R.string.upcoming_title),
                rows = rows,
                // The spare height goes half above and half below each row's texts.
                rowVerticalPaddingDp = ROW_PADDING_DP + layout.extraRowPaddingDp / 2,
            )
        }
    }
}
