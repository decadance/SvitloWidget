package app.svitlograf.widget.look

import android.content.Context
import app.svitlograf.R
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.WidgetLook
import app.svitlograf.schedule.ScheduleFormatter
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetFont
import app.svitlograf.widget.WidgetTexts

/**
 * Every text the looks show, finished and in the app's language, with the sizes of the ones that
 * autosize upstream, fitted in code. Without a next switch (not set up, no schedule, nothing more
 * to come) the idle text fills [label], [twoLine] and [until], [untilWord] is empty and [time] is
 * "—"; the look then has no countdown.
 */
data class LookTexts(
    /** "Power is on", or "Set up the widget". */
    val status: String,
    /** "Off at 14:00", "Off tomorrow at 14:00"; in the No background look "Off at 14:00 · in ". */
    val label: String,
    /** "until" or "until tmrw", over [time]. */
    val untilWord: String,
    /** "Off at\n14:00" on two lines. */
    val twoLine: String,
    /** "until 14:00" or "until 14:00 tmrw". */
    val until: String,
    /** The switch time, "24:00" at midnight; "—" when there is none. */
    val time: String,
    /** The address and when the schedule was fetched. */
    val subtitle: String,
    /** Today's outage hours, "Today: 14:00–18:00"; null without today's schedule. */
    val intervals: String?,
    val today: String,
    val tomorrow: String,
    /** The refresh button's description. */
    val refresh: String,
    /** The fitted size of [untilWord] in the 1×1 time look, sp. */
    val untilWordSp: Float = 0f,
    /** The fitted size of [time] in the 1×1 time look, sp. */
    val timeSp: Float = 0f,
    /** The fitted size of [until] in the looks that autosize it, sp. */
    val untilSp: Float = 0f,
) {
    /** How wide a text may get: the widget's width less [insetDp], from [maxSp] down to [minSp]. */
    private class Fit(
        val insetDp: Float,
        val maxSp: Float,
        val minSp: Float,
        val medium: Boolean,
    )

    companion object {
        private const val IDLE_TIME = "—"

        private val TIME_WORD_FIT = Fit(insetDp = 16f, maxSp = 12f, minSp = 8f, medium = true)
        private val TIME_FIT = Fit(insetDp = 16f, maxSp = 28f, minSp = 10f, medium = true)
        private val PILL_UNTIL_FIT = Fit(insetDp = 76f, maxSp = 13f, minSp = 8f, medium = true)
        private val DAY_UNTIL_FIT = Fit(insetDp = 27f, maxSp = 12f, minSp = 8f, medium = false)
        private val COLUMN_UNTIL_FIT = Fit(insetDp = 16f, maxSp = 12f, minSp = 9f, medium = false)
        private val DIAL_UNTIL_FIT = Fit(insetDp = 48f, maxSp = 12f, minSp = 9f, medium = false)

        /** The texts [look] shows for [data] in a widget [box]; [ctx] is localized. */
        fun create(
            ctx: Context,
            look: WidgetLook,
            data: WidgetData,
            snapshot: PowerSnapshot,
            box: LookBox,
        ): LookTexts {
            val texts = WidgetTexts(ctx, data, snapshot)
            val power = if (data.configured) snapshot.power else Power.UNKNOWN
            val next = snapshot.nextChange.takeIf { data.configured && power != Power.UNKNOWN }

            // Upstream's three idle texts: the classic widget's others point at a refresh button
            // or a long explanation that these looks have no room for.
            val idle = ctx.getString(
                when {
                    !data.configured -> R.string.setup_hint
                    power == Power.UNKNOWN -> R.string.not_published
                    else -> R.string.no_change
                },
            )
            val time = next?.let(texts::clockTime) ?: IDLE_TIME
            val tomorrow = next?.let(texts::isTomorrow) == true

            val base = LookTexts(
                status = status(ctx, data, power),
                label = when {
                    next == null -> idle
                    // The demo has no countdown for "· in " to lead to.
                    look == WidgetLook.NO_BACKGROUND && !data.demo ->
                        texts.countdownLabel(next, short = false)
                    else -> texts.nextChangeLine(next)
                },
                untilWord = if (next == null) {
                    ""
                } else {
                    ctx.getString(
                        if (tomorrow) R.string.c_until_word_tomorrow else R.string.c_until_word,
                    )
                },
                twoLine = if (next == null) {
                    idle
                } else {
                    ctx.getString(
                        if (power == Power.ON) R.string.c_off_two else R.string.c_on_two,
                        time,
                    )
                },
                until = if (next == null) {
                    idle
                } else {
                    ctx.getString(
                        if (tomorrow) R.string.c_until_tomorrow else R.string.c_until,
                        time,
                    )
                },
                time = time,
                subtitle = texts.subtitle(),
                intervals = snapshot.today?.let { intervals(ctx, it) },
                today = ctx.getString(R.string.today),
                tomorrow = ctx.getString(R.string.tomorrow),
                refresh = ctx.getString(R.string.refresh),
            )

            return base.fitted(ctx, look, box)
        }

        private fun status(ctx: Context, data: WidgetData, power: Power): String =
            ctx.getString(
                when {
                    !data.configured -> R.string.power_setup
                    power == Power.ON -> R.string.power_on
                    power == Power.OFF -> R.string.power_off
                    else -> R.string.power_unknown
                },
            )

        private fun intervals(ctx: Context, today: DaySlots): String =
            ctx.getString(
                R.string.intervals_today,
                ScheduleFormatter.formatDay(today) ?: ctx.getString(R.string.no_outages),
            )
    }

    private fun fitted(ctx: Context, look: WidgetLook, box: LookBox): LookTexts = when (look) {
        WidgetLook.TIME -> copy(
            untilWordSp = fit(ctx, untilWord, TIME_WORD_FIT, box),
            timeSp = fit(ctx, time, TIME_FIT, box),
        )
        WidgetLook.PILL -> copy(untilSp = fit(ctx, until, PILL_UNTIL_FIT, box))
        WidgetLook.DAY -> copy(untilSp = fit(ctx, until, DAY_UNTIL_FIT, box))
        WidgetLook.COLUMN -> copy(untilSp = fit(ctx, until, COLUMN_UNTIL_FIT, box))
        WidgetLook.DIAL -> copy(untilSp = fit(ctx, until, DIAL_UNTIL_FIT, box))
        else -> this
    }

    private fun fit(ctx: Context, text: String, fit: Fit, box: LookBox): Float {
        val weight = if (fit.medium) WidgetFont.MEDIUM else WidgetFont.REGULAR

        return TextFitter.sp(
            ctx,
            text,
            widthDp = box.widthDp - fit.insetDp,
            range = fit.minSp..fit.maxSp,
            typeface = WidgetFont.TEXT.typeface(weight),
        )
    }
}
