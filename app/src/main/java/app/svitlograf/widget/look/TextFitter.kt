package app.svitlograf.widget.look

import android.content.Context
import android.graphics.Typeface
import android.text.TextPaint
import android.util.TypedValue
import kotlin.math.max

/**
 * Fits text to a width in code. RemoteViews can't autosize a TextView from the app, and a
 * Glance box doesn't tell the launcher's autosize its width either, so the size is chosen here
 * and sent as a fixed one: deterministic and testable.
 */
object TextFitter {
    private const val STEP_SP = 0.5f
    private const val TABULAR_FIGURES = "tnum"

    private const val LONG_COUNTDOWN_MS = 10 * 3_600_000L
    private const val HOUR_MS = 3_600_000L

    /** The widest a countdown to [millisLeft] gets: its digits are all as wide as an 8. */
    fun timerSample(millisLeft: Long): String = when {
        millisLeft >= LONG_COUNTDOWN_MS -> "88:88:88"
        millisLeft >= HOUR_MS -> "8:88:88"
        else -> "88:88"
    }

    /**
     * The largest size in [range], in half-sp steps, at which [text] fits [widthDp]; the range's
     * start when none does. [typeface] is the one [text] is drawn in.
     */
    fun sp(
        ctx: Context,
        text: String,
        widthDp: Float,
        range: ClosedFloatingPointRange<Float>,
        typeface: Typeface,
    ): Float {
        val widthPx = widthDp * ctx.resources.displayMetrics.density
        val paint = paint(typeface)

        var size = range.endInclusive
        while (size > range.start) {
            paint.textSize = pixels(ctx, size)
            if (widest(paint, text) <= widthPx) return size

            size -= STEP_SP
        }

        return range.start
    }

    /** The width of the widest line of [text] in [typeface] at [sp], dp. */
    fun widthDp(ctx: Context, text: String, sp: Float, typeface: Typeface): Float {
        val paint = paint(typeface).also { it.textSize = pixels(ctx, sp) }

        return widest(paint, text) / ctx.resources.displayMetrics.density
    }

    private fun paint(typeface: Typeface) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).also {
        it.typeface = typeface
        it.fontFeatureSettings = TABULAR_FIGURES
    }

    private fun pixels(ctx: Context, sp: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, ctx.resources.displayMetrics)

    private fun widest(paint: TextPaint, text: String): Float =
        text.lines().fold(0f) { widest, line -> max(widest, paint.measureText(line)) }
}
