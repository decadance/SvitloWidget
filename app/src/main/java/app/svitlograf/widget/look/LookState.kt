package app.svitlograf.widget.look

import android.content.Context
import android.os.Build
import app.svitlograf.localization.withLanguage
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.widget.TimerStyle
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetFont
import app.svitlograf.widget.timeline.TimelineLayers
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDateTime

/** The size of a widget in dp, and the screen density its masks are drawn for. */
data class LookBox(val widthDp: Int, val heightDp: Int, val density: Float) {
    /** [dp] in px, at least [MIN_PX]. */
    fun px(dp: Int): Int = max(MIN_PX, (dp * density).roundToInt())

    private companion object {
        const val MIN_PX = 8
    }
}

/** The masks a look draws: today's bar or ring (or the progress ring), and tomorrow's bar. */
data class LookMasks(val today: TimelineLayers?, val tomorrow: TimelineLayers? = null)

/**
 * What one of the looks (the Material 3 layouts of Android 12+) shows at one size, as finished,
 * localized data: its texts with fitted sizes, the countdown and the drawn masks. A look's
 * composable only places these.
 */
data class LookState(
    val look: WidgetLook,
    val power: Power,
    val texts: LookTexts,
    val timer: LookTimer,
    val masks: LookMasks?,
) {
    companion object {
        /**
         * The state of the look [data] chooses for a widget [widthDp] by [heightDp]; null when the
         * classic widget draws that size (the Classic and pill choices, and every size below
         * Android 12). The look is chosen for [sizeClass], the widget's portrait size class, or for
         * the size drawn when it is null. Asks no system service, so previews can call it.
         */
        fun create(
            context: Context,
            data: WidgetData,
            widthDp: Int,
            heightDp: Int,
            sizeClass: WidgetSizeClass? = null,
        ): LookState? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null

            val look = data.looks.look(sizeClass ?: WidgetSizeClass.of(widthDp, heightDp))
            if (look.classic) return null

            val ctx = context.withLanguage(data.language)
            val box = LookBox(widthDp, heightDp, ctx.resources.displayMetrics.density)

            return Builder(ctx, look, data, box).build()
        }
    }

    /** A look's horizontal bar: its width is the widget's less [insetDp]. */
    private class BarSpec(val insetDp: Int, val heightDp: Int)

    /** Works one look's state out of the data. */
    private class Builder(
        private val ctx: Context,
        private val look: WidgetLook,
        private val data: WidgetData,
        private val box: LookBox,
    ) {
        private val snapshot = PowerSnapshot.build(data.region, data.place?.group, data.now)
        private val power = if (data.configured) snapshot.power else Power.UNKNOWN
        private val next = snapshot.nextChange.takeIf { data.configured && power != Power.UNKNOWN }
        private val texts = LookTexts.create(ctx, look, data, snapshot, box)

        fun build() = LookState(look, power, texts, timer(), masks())

        private fun timer(): LookTimer {
            val fit = TIMER_FITS[look] ?: return LookTimer(null, 0f, TimerStyle.SEMIBOLD)
            val endElapsed = next
                ?.takeUnless { data.demo }
                ?.let { data.elapsedNow + ScheduleCalculator.millisBetween(data.now, it) }
                ?: return LookTimer(null, fit.maxSp, fit.style)

            val sample = TextFitter.timerSample(endElapsed - data.elapsedNow)
            val size = TextFitter.sp(
                ctx,
                sample,
                widthDp = timerWidthDp(fit),
                range = fit.minSp..fit.maxSp,
                typeface = WidgetFont.DISPLAY.typeface(fit.style.weight),
            )

            return LookTimer(endElapsed, size, fit.style)
        }

        private fun timerWidthDp(fit: TimerFit): Float {
            val beside = if (fit.besideTwoLine) {
                TextFitter.widthDp(
                    ctx,
                    texts.twoLine,
                    sp = TWO_LINE_SP,
                    typeface = WidgetFont.TEXT.typeface(WidgetFont.REGULAR),
                )
            } else {
                0f
            }

            return box.widthDp - fit.insetDp - beside
        }

        private fun masks(): LookMasks? {
            val painter = MaskPainter(box.density)
            val today = snapshot.today
            val nowHour = hourOfDay(data.now).takeIf { today != null }
            val smaller = min(box.widthDp, box.heightDp)

            fun bar(spec: BarSpec, day: DaySlots?, hour: Float?) = painter.bar(
                widthPx = box.px(box.widthDp - spec.insetDp),
                heightPx = box.px(spec.heightDp),
                day = day,
                nowHour = hour,
                vertical = false,
            )

            return when (look) {
                WidgetLook.RING -> LookMasks(
                    painter.progress(box.px(smaller), elapsedShare(), off = power == Power.OFF),
                )
                WidgetLook.COUNTDOWN_BAR, WidgetLook.BAR ->
                    LookMasks(bar(THIN_BAR, today, nowHour))
                WidgetLook.COUNTDOWN, WidgetLook.WIDE_COUNTDOWN ->
                    LookMasks(bar(THICK_BAR, today, nowHour))
                WidgetLook.TWO_DAYS -> LookMasks(
                    today = bar(DAYS_BAR, today, nowHour),
                    tomorrow = bar(DAYS_BAR, snapshot.tomorrow, hour = null),
                )
                WidgetLook.DAY -> LookMasks(
                    painter.bar(
                        widthPx = box.px(DAY_BAR_WIDTH_DP),
                        heightPx = box.px(box.heightDp - DAY_BAR_INSET_DP),
                        day = today,
                        nowHour = nowHour,
                        vertical = true,
                    ),
                )
                WidgetLook.DIAL -> LookMasks(painter.ring(box.px(smaller), today, nowHour))
                WidgetLook.WIDE_DIAL -> LookMasks(
                    painter.ring(box.px(box.heightDp - WIDE_DIAL_INSET_DP), today, nowHour),
                )
                else -> null
            }
        }

        private fun elapsedShare(): Float {
            val days = data.region?.days(data.place?.group.orEmpty()).orEmpty()

            return ScheduleCalculator.elapsedShare(snapshot, days, data.now)
        }

        private fun hourOfDay(now: LocalDateTime): Float =
            now.hour + now.minute / MINUTES_PER_HOUR + now.second / SECONDS_PER_HOUR

        private companion object {
            const val MINUTES_PER_HOUR = 60f
            const val SECONDS_PER_HOUR = 3600f
            const val TWO_LINE_SP = 12f

            const val DAY_BAR_WIDTH_DP = 12
            const val DAY_BAR_INSET_DP = 28
            const val WIDE_DIAL_INSET_DP = 24

            /** A bar this much narrower than the widget and this high, dp. */
            val THIN_BAR = BarSpec(insetDp = 32, heightDp = 14)
            val THICK_BAR = BarSpec(insetDp = 32, heightDp = 16)
            val DAYS_BAR = BarSpec(insetDp = 28, heightDp = 20)

            /** Upstream's countdown sizes and autosize ranges (`widget_c<xx>.xml`) per look. */
            val TIMER_FITS = mapOf(
                WidgetLook.SHAPE to TimerFit(15f, 8f, TimerStyle.SEMIBOLD, 28f),
                WidgetLook.RING to TimerFit(14f, 8f, TimerStyle.SEMIBOLD, 28f),
                WidgetLook.STATUS to TimerFit(13f, 13f, TimerStyle.REGULAR, 0f),
                WidgetLook.COUNTDOWN_BAR to
                    TimerFit(30f, 12f, TimerStyle.MEDIUM, 32f, besideTwoLine = true),
                WidgetLook.PILL to TimerFit(22f, 10f, TimerStyle.SEMIBOLD, 76f),
                WidgetLook.DAY to TimerFit(15f, 8f, TimerStyle.SEMIBOLD, 27f),
                WidgetLook.COLUMN to TimerFit(18f, 8f, TimerStyle.SEMIBOLD, 16f),
                WidgetLook.DIAL to TimerFit(26f, 12f, TimerStyle.MEDIUM, 48f),
                WidgetLook.COUNTDOWN to TimerFit(34f, 12f, TimerStyle.MEDIUM, 32f),
                WidgetLook.TWO_DAYS to TimerFit(13f, 13f, TimerStyle.SEMIBOLD, 0f),
                WidgetLook.BAR to TimerFit(20f, 20f, TimerStyle.SEMIBOLD, 0f),
                WidgetLook.NO_BACKGROUND to TimerFit(15f, 15f, TimerStyle.SHADOW, 0f),
                WidgetLook.WIDE_COUNTDOWN to TimerFit(38f, 12f, TimerStyle.REGULAR, 32f),
                WidgetLook.WIDE_DIAL to TimerFit(32f, 12f, TimerStyle.MEDIUM, 158f),
            )
        }
    }
}
