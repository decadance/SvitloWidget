package app.svitlograf.widget.layout

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import kotlin.math.max

/**
 * The font a launcher gives views without a font of their own: its DeviceDefault theme's, which
 * on Pixels is Google Sans and runs taller and wider than the font the layout is planned with.
 * [scale] says how much, so the planner leaves room for it.
 */
object DeviceFont {
    private const val MEASURE_SIZE_PX = 100f
    private const val SAMPLE = "0123456789 Power is off"

    @Volatile
    private var cachedScale: Float? = null

    /** The launcher's default typeface; the platform's one when it can't be told. */
    fun typeface(ctx: Context): Typeface {
        val family = runCatching {
            val attributes = ctx.obtainStyledAttributes(
                android.R.style.TextAppearance_DeviceDefault,
                intArrayOf(android.R.attr.fontFamily),
            )

            try {
                attributes.getString(0)
            } finally {
                attributes.recycle()
            }
        }.getOrNull()

        return family?.let { Typeface.create(it, Typeface.NORMAL) } ?: Typeface.DEFAULT
    }

    /**
     * How much taller or wider text is in the launcher's font than in the platform's default:
     * at least 1, the larger of the line height ratio and the width ratio of a sample.
     */
    fun scale(ctx: Context): Float = cachedScale ?: measure(ctx).also { cachedScale = it }

    private fun measure(ctx: Context): Float {
        val device = paint(typeface(ctx))
        val platform = paint(Typeface.DEFAULT)

        val lineRatio = lineHeight(device) / lineHeight(platform)
        val widthRatio = device.measureText(SAMPLE) / platform.measureText(SAMPLE)

        return max(1f, max(lineRatio, widthRatio)).takeIf { it.isFinite() } ?: 1f
    }

    private fun paint(typeface: Typeface) = Paint(Paint.ANTI_ALIAS_FLAG).also {
        it.typeface = typeface
        it.textSize = MEASURE_SIZE_PX
    }

    private fun lineHeight(paint: Paint): Float =
        paint.fontMetrics.let { it.descent - it.ascent }
}
