package app.svitlograf.widget.timeline

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import app.svitlograf.model.DaySlots
import app.svitlograf.widget.WidgetFont
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Renders the widget's power timeline — a bar per day with the outages, the "now" marker and an
 * hour scale — in one drawing pass onto the alpha masks of [TimelineLayers].
 */
class TimelinePainter(private val content: TimelineContent, private val style: TimelineStyle) {
    companion object {
        const val BAR_HEIGHT_DP = 14f
        private const val ROW_GAP_DP = 8f
        private const val PAD_DP = 4f
        private const val HOUR_SCALE_DP = 15f

        private const val MIN_WIDTH_PX = 16
        private const val OPAQUE_ALPHA = 255

        private const val LABEL_TEXT_DP = 12.5f
        private const val LABEL_END_PAD_DP = 10f
        private const val EMPTY_TEXT_DP = 11f
        private const val EMPTY_TEXT_ALPHA = 200
        private const val SCALE_TEXT_DP = 10.5f
        private const val SCALE_TEXT_ALPHA = 170

        /** Share of the text size that moves a baseline down so the text sits centred on a bar. */
        private const val TEXT_CENTER_SHIFT = 0.35f

        private const val END_INSET_DP = 1f
        private const val SEGMENT_GAP_DP = 3f
        private const val MIN_SEGMENT_PX = 0.5f

        private const val PAST_ALPHA = 95
        private const val NOTCH_HALF_WIDTH_DP = 3.5f
        private const val MARKER_HALF_WIDTH_DP = 1.75f
        private const val MARKER_INSET_DP = 1f
        private const val MARKER_RADIUS_DP = 2f

        private const val HOURS_PER_DAY = 24
        private const val SCALE_STEP_HOURS = 6
        private val SCALE_HOURS = 0..HOURS_PER_DAY step SCALE_STEP_HOURS
        private val MINUTES_PER_DAY = TimeUnit.DAYS.toMinutes(1).toFloat()
        private val MINUTES_PER_HOUR = TimeUnit.HOURS.toMinutes(1).toInt()

        /**
         * Bitmap height in dp at the default bar height; WidgetLayoutPlanner plans the layout with
         * it.
         */
        fun heightDp(showTomorrow: Boolean, showHourScale: Boolean): Float =
            height(showTomorrow, showHourScale, BAR_HEIGHT_DP, unit = 1f)

        /**
         * Pad, today's bar, the gap and tomorrow's bar, pad, the hour scale; [unit] is 1 for dp or
         * the density for px.
         */
        private fun height(
            showTomorrow: Boolean,
            showHourScale: Boolean,
            barHeightDp: Float,
            unit: Float,
        ): Float {
            val pad = PAD_DP * unit
            val bar = barHeightDp * unit
            val bars = if (showTomorrow) bar + bar else bar
            val gap = if (showTomorrow) ROW_GAP_DP * unit else 0f
            val scale = if (showHourScale) HOUR_SCALE_DP * unit else 0f

            return pad + bars + gap + pad + scale
        }
    }

    fun paint(): TimelineLayers {
        var top = pad
        paintRow(top, content.today, content.todayLabel, isToday = true)

        if (style.showTomorrow) {
            top += barHeight + rowGap
            paintRow(top, content.tomorrow, content.tomorrowLabel, isToday = false)
        }

        if (style.showHourScale) paintScale(lastRowTop = top)

        return TimelineLayers(
            trackLayer.bitmap,
            onLayer.bitmap,
            offLayer.bitmap,
            textLayer.bitmap,
            markerLayer.bitmap,
        )
    }

    private val density = style.density
    private val barHeight = style.barHeightDp * density
    private val rowGap = ROW_GAP_DP * density
    private val pad = PAD_DP * density
    private val width = style.widthPx.coerceAtLeast(MIN_WIDTH_PX)
    private val height = height(
        style.showTomorrow,
        style.showHourScale,
        style.barHeightDp,
        unit = density,
    ).toInt()

    private val trackLayer = MaskLayer(width, height)
    private val onLayer = MaskLayer(width, height)
    private val offLayer = MaskLayer(width, height)
    private val textLayer = MaskLayer(width, height)
    private val markerLayer = MaskLayer(width, height)

    private val solidPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = OPAQUE_ALPHA }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = LABEL_TEXT_DP * density
        typeface = WidgetFont.TEXT.typeface(WidgetFont.MEDIUM)
    }
    private val emptyPaint = Paint(labelPaint).apply {
        textSize = EMPTY_TEXT_DP * density
        textAlign = Paint.Align.CENTER
        alpha = EMPTY_TEXT_ALPHA
    }
    private val scalePaint = Paint(labelPaint).apply {
        textSize = SCALE_TEXT_DP * density
        alpha = SCALE_TEXT_ALPHA
        typeface = WidgetFont.TEXT.typeface(WidgetFont.REGULAR)
    }
    private val pastPaint = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        alpha = PAST_ALPHA
    }
    private val clearPaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val rect = RectF()

    /**
     * The label column is as wide as the longest label, so narrow widgets keep room for the bars.
     */
    private val labelColumnWidth = if (style.showBarLabels) {
        val tomorrowWidth =
            if (style.showTomorrow) labelPaint.measureText(content.tomorrowLabel) else 0f
        val todayWidth = labelPaint.measureText(content.todayLabel)

        maxOf(todayWidth, tomorrowWidth) + LABEL_END_PAD_DP * density
    } else {
        0f
    }
    private val barsLeft = labelColumnWidth
    private val barsRight = width - END_INSET_DP * density
    private val barsSpan = barsRight - barsLeft
    private val segmentGap = SEGMENT_GAP_DP * density
    private val barRadius = barHeight / 2
    private val minuteOfDay = content.now.hour * MINUTES_PER_HOUR + content.now.minute
    private val nowX = barsLeft + barsSpan * minuteOfDay / MINUTES_PER_DAY

    private fun paintRow(top: Float, day: DaySlots?, label: String, isToday: Boolean) {
        if (style.showBarLabels) {
            textLayer.canvas().drawText(label, 0f, centredBaseline(top, labelPaint), labelPaint)
        }

        if (day == null) {
            paintNoSchedule(top)
        } else {
            paintSegments(top, day)
            if (isToday) paintNow(top)
        }
    }

    private fun paintNoSchedule(top: Float) {
        rect.set(barsLeft, top, barsRight, top + barHeight)
        trackLayer.canvas().drawRoundRect(rect, barRadius, barRadius, solidPaint)

        val centerX = (barsLeft + barsRight) / 2
        textLayer.canvas().drawText(
            content.noScheduleLabel,
            centerX,
            centredBaseline(top, emptyPaint),
            emptyPaint,
        )
    }

    /** Draws each run of equal slots as one rounded segment, on the "on" or the "off" layer. */
    private fun paintSegments(top: Float, day: DaySlots) {
        var runStart = 0
        while (runStart < DaySlots.SLOTS) {
            var runEnd = runStart
            while (runEnd < DaySlots.SLOTS && day.off[runEnd] == day.off[runStart]) runEnd++

            paintSegment(top, runStart, runEnd, if (day.off[runStart]) offLayer else onLayer)
            runStart = runEnd
        }
    }

    private fun paintSegment(top: Float, startSlot: Int, endSlot: Int, layer: MaskLayer) {
        val startX = slotX(startSlot) + if (startSlot == 0) 0f else segmentGap / 2
        val endX = slotX(endSlot) - if (endSlot == DaySlots.SLOTS) 0f else segmentGap / 2
        if (endX - startX <= MIN_SEGMENT_PX) return

        val cornerRadius = minOf(barRadius, (endX - startX) / 2)
        rect.set(startX, top, endX, top + barHeight)
        layer.canvas().drawRoundRect(rect, cornerRadius, cornerRadius, solidPaint)
    }

    /**
     * Dims what is already past, cuts a notch around the "now" marker and draws the marker into
     * it.
     */
    private fun paintNow(top: Float) {
        val notchHalfWidth = NOTCH_HALF_WIDTH_DP * density

        for (layer in listOf(onLayer, offLayer)) {
            val canvas = layer.drawnCanvas() ?: continue
            canvas.drawRect(barsLeft, top, nowX, top + barHeight, pastPaint)
            canvas.drawRect(
                nowX - notchHalfWidth,
                top - pad,
                nowX + notchHalfWidth,
                top + barHeight + pad,
                clearPaint,
            )
        }

        val markerHalfWidth = MARKER_HALF_WIDTH_DP * density
        val markerInset = MARKER_INSET_DP * density
        val markerRadius = MARKER_RADIUS_DP * density
        rect.set(
            nowX - markerHalfWidth,
            top - pad + markerInset,
            nowX + markerHalfWidth,
            top + barHeight + pad - markerInset,
        )
        markerLayer.canvas().drawRoundRect(rect, markerRadius, markerRadius, solidPaint)
    }

    private fun paintScale(lastRowTop: Float) {
        val baseY = lastRowTop + barHeight + pad + scalePaint.textSize
        val canvas = textLayer.canvas()

        for (hour in SCALE_HOURS) {
            scalePaint.textAlign = when (hour) {
                0 -> Paint.Align.LEFT
                HOURS_PER_DAY -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }

            val hourX = barsLeft + barsSpan * hour / HOURS_PER_DAY
            canvas.drawText("%02d".format(Locale.US, hour), hourX, baseY, scalePaint)
        }
    }

    private fun slotX(slot: Int) = barsLeft + barsSpan * slot / DaySlots.SLOTS

    private fun centredBaseline(top: Float, paint: Paint) =
        top + barHeight / 2 + paint.textSize * TEXT_CENTER_SHIFT

    /**
     * An alpha mask whose bitmap is allocated on the first draw, so layers nothing is drawn on stay
     * null.
     */
    private class MaskLayer(width: Int, height: Int) {
        /** Null while nothing has been drawn. */
        val bitmap: Bitmap?
            get() = if (lazyBitmap.isInitialized()) lazyBitmap.value else null

        /** The layer's canvas; the first call allocates the bitmap. */
        fun canvas(): Canvas = lazyCanvas.value

        /** The canvas only if something has been drawn already, so nothing gets allocated. */
        fun drawnCanvas(): Canvas? = if (lazyCanvas.isInitialized()) lazyCanvas.value else null

        private val lazyBitmap = lazy { createBitmap(width, height, Bitmap.Config.ALPHA_8) }
        private val lazyCanvas = lazy { Canvas(lazyBitmap.value) }
    }
}
