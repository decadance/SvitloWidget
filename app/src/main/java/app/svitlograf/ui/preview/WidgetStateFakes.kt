package app.svitlograf.ui.preview

import android.content.Context
import android.widget.RemoteViews
import app.svitlograf.widget.CountdownState
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.UpcomingRow
import app.svitlograf.widget.UpcomingState
import app.svitlograf.widget.WidgetColors
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetHeaderState
import app.svitlograf.widget.WidgetState
import app.svitlograf.widget.timeline.TimelineLayers

/**
 * Widget states for the Glance previews, built from [WidgetDataFakes] the way the widget builds
 * them. [Context] is the preview's own (`androidx.glance.LocalContext`): strings and timeline
 * bitmaps need one, and nothing here asks a system service.
 */
object WidgetStateFakes {
    /** The usual widget: 4×2 cells on a phone. */
    const val MEDIUM_WIDTH_DP = 340
    const val MEDIUM_HEIGHT_DP = 205

    /** 2×1 cells: status, next switch under it and the pill. */
    const val MINI_WIDTH_DP = 180
    const val MINI_HEIGHT_DP = 100

    /** 4×4 cells: the upcoming outages list. */
    const val TALL_WIDTH_DP = 340
    const val TALL_HEIGHT_DP = 430

    /** Power on, a countdown to the next outage, both days' bars and interval texts. */
    fun medium(ctx: Context): WidgetState =
        widget(ctx, WidgetDataFakes.configured, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP)

    fun mini(ctx: Context): WidgetState =
        widget(ctx, WidgetDataFakes.configured, MINI_WIDTH_DP, MINI_HEIGHT_DP)

    /** Power off now, with the upcoming outages listed. */
    fun tall(ctx: Context): WidgetState =
        widget(ctx, WidgetDataFakes.outageNow, TALL_WIDTH_DP, TALL_HEIGHT_DP)

    fun emergency(ctx: Context): WidgetState =
        widget(ctx, WidgetDataFakes.emergency, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP)

    /** An address without a region or group: the setup prompt. */
    fun notSet(ctx: Context): WidgetState =
        widget(ctx, WidgetDataFakes.notSet, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP)

    fun headerPowerOn(ctx: Context): WidgetHeaderState = medium(ctx).header

    fun headerPowerOff(ctx: Context): WidgetHeaderState =
        widget(ctx, WidgetDataFakes.outageNow, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP).header

    fun headerNotSet(ctx: Context): WidgetHeaderState = notSet(ctx).header

    /** The channel says "power on" as scheduled: "· факт: є 2 год 25 хв". */
    fun headerActual(ctx: Context): WidgetHeaderState =
        widget(ctx, WidgetDataFakes.actual, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP).header

    /** The channel says "power off" while the schedule says on: "⚠ · факт: нема 36 хв". */
    fun headerActualMismatch(ctx: Context): WidgetHeaderState =
        widget(ctx, WidgetDataFakes.actualMismatch, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP).header

    /** The channel was last read two hours ago: "· факт: ?". */
    fun headerActualUnknown(ctx: Context): WidgetHeaderState =
        widget(ctx, WidgetDataFakes.actualStale, MEDIUM_WIDTH_DP, MEDIUM_HEIGHT_DP).header

    /** "Off at 16:00 · in " and a live countdown. */
    fun countdown(ctx: Context): CountdownState = requireNotNull(medium(ctx).countdown)

    /** The setup hint in the pill, without a countdown. */
    fun countdownIdle(ctx: Context): CountdownState = requireNotNull(notSet(ctx).countdown)

    /** "Back at …" and a live countdown in the bigger text of tall widgets. */
    fun countdownLarge(ctx: Context): CountdownState = requireNotNull(tall(ctx).countdown)

    /** The [state]'s chronometer in [colors], as `CountdownPill` builds it; null: no countdown. */
    fun countdownViews(ctx: Context, state: CountdownState, colors: WidgetColors): RemoteViews? =
        CountdownViews.create(
            ctx,
            state.endElapsed,
            state.textSizeSp,
            state.style,
            colors.onPill,
        )

    /** Both days' bars with labels and the hour scale, [MEDIUM_WIDTH_DP] wide. */
    fun timeline(ctx: Context): TimelineLayers = requireNotNull(medium(ctx).timeline)

    /** Five outages, from the one going on now to tomorrow's last. */
    fun upcoming(ctx: Context): UpcomingState = requireNotNull(tall(ctx).upcoming)

    /** The list rows' top and bottom padding in [upcoming], dp. */
    fun upcomingRowPaddingDp(ctx: Context): Float = upcoming(ctx).rowVerticalPaddingDp

    /** A list line without an outage: tomorrow's schedule isn't published yet. */
    fun upcomingNote(ctx: Context): UpcomingRow {
        val state = widget(ctx, WidgetDataFakes.tomorrowUnknown, TALL_WIDTH_DP, TALL_HEIGHT_DP)

        return requireNotNull(state.upcoming).rows.first { row -> !row.outage }
    }

    /** The whole widget for [data] at [widthDp] × [heightDp]. */
    private fun widget(ctx: Context, data: WidgetData, widthDp: Int, heightDp: Int): WidgetState =
        WidgetState.create(ctx, data, widthDp, heightDp)
}
