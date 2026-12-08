package app.svitlograf.tv

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import app.svitlograf.DaySlots
import app.svitlograf.R
import app.svitlograf.Timeline
import app.svitlograf.TimelineLayers
import com.google.android.material.color.MaterialColors
import java.time.LocalDateTime

/** Today/tomorrow bars from [Timeline], scaled up for viewing from the couch. */
class TimelineView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    private var today: DaySlots? = null
    private var tomorrow: DaySlots? = null
    private var now: LocalDateTime = LocalDateTime.now()
    private var layers: TimelineLayers? = null
    private val scale = 1.6f
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)

    private val cTrack = MaterialColors.getColor(this, com.google.android.material.R.attr.colorSurfaceContainerHighest)
    private val cText = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurfaceVariant)
    private val cMarker = MaterialColors.getColor(this, com.google.android.material.R.attr.colorOnSurface)
    private val cOn = ctx.getColor(R.color.power_on)
    private val cOff = ctx.getColor(R.color.power_off)

    fun set(today: DaySlots?, tomorrow: DaySlots?, now: LocalDateTime) {
        this.today = today; this.tomorrow = tomorrow; this.now = now
        layers = null
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = resources.displayMetrics.density * scale
        val h = (Timeline.heightDp(2, true) * d).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { layers = null }

    override fun onDraw(canvas: Canvas) {
        if (width == 0) return
        val labels = Timeline.Labels(context.getString(R.string.today), context.getString(R.string.tomorrow), context.getString(R.string.no_schedule_yet))
        val l = layers ?: Timeline.render(
            width, resources.displayMetrics.density * scale, today, tomorrow, now,
            showTomorrow = true, showLabels = true, showScale = true, labels = labels,
        ).also { layers = it }
        fun draw(b: android.graphics.Bitmap?, color: Int) {
            b ?: return
            paint.color = color
            canvas.drawBitmap(b, 0f, 0f, paint)
        }
        draw(l.track, cTrack); draw(l.on, cOn); draw(l.off, cOff); draw(l.text, cText); draw(l.marker, cMarker)
    }
}
