package app.svitlograf.widget.look

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.core.graphics.createBitmap
import app.svitlograf.model.DaySlots
import app.svitlograf.widget.timeline.TimelineLayers
import kotlin.math.cos
import kotlin.math.sin

/**
 * Draws the looks' bars, rings and progress arcs as alpha-only masks that the look tints, like
 * the classic widget's timeline ([TimelineLayers]). A port of upstream's `Masks`. [density] sets
 * the gaps, the marker and the bars' thickness.
 */
class MaskPainter(private val density: Float) {
    /** A bar [widthPx] by [heightPx]: the day's runs, and a "now" marker when [nowHour] is set. */
    fun bar(
        widthPx: Int,
        heightPx: Int,
        day: DaySlots?,
        nowHour: Float?,
        vertical: Boolean,
    ): TimelineLayers {
        val masks = Masks(widthPx, heightPx)
        val geometry = BarGeometry(widthPx, heightPx, vertical)

        if (day == null) {
            masks.draw(Layer.TRACK) {
                val rect = geometry.rect(0f, geometry.length)

                it.drawRoundRect(rect, geometry.radius, geometry.radius, paint())
            }

            return masks.layers()
        }

        val nowPosition = nowHour?.let { it / HOURS * geometry.length }

        runs(day).forEach { drawBarRun(masks, geometry, it, nowPosition) }
        nowPosition?.let { drawBarMarker(masks, geometry, it) }

        return masks.layers()
    }

    /** A ring of [sizePx]: the day as arcs round the dial, and the "now" dot. */
    fun ring(sizePx: Int, day: DaySlots?, nowHour: Float?): TimelineLayers {
        val masks = Masks(sizePx, sizePx)
        val geometry = RingGeometry(sizePx, strokeShare = RING_STROKE)

        if (day == null) {
            masks.draw(Layer.TRACK) {
                it.drawOval(geometry.oval, geometry.line(paint(), round = false))
            }

            return masks.layers()
        }

        val nowDegrees = nowHour?.let { it / HOURS * FULL_CIRCLE + START_DEGREES }

        runs(day).forEach { drawRingRun(masks, geometry, it, nowDegrees) }
        nowDegrees?.let { drawRingMarker(masks, geometry, it) }

        return masks.layers()
    }

    /** A ring of [sizePx] filled [share] of the way round, in the off or on colour. */
    fun progress(sizePx: Int, share: Float, off: Boolean): TimelineLayers {
        val masks = Masks(sizePx, sizePx)
        val geometry = RingGeometry(sizePx, strokeShare = PROGRESS_STROKE, inset = density)

        masks.draw(Layer.TRACK) {
            it.drawOval(geometry.oval, geometry.line(paint(), round = false))
        }

        if (share > 0f) {
            masks.draw(if (off) Layer.OFF else Layer.ON) {
                it.drawArc(
                    geometry.oval,
                    START_DEGREES,
                    share * FULL_CIRCLE,
                    false,
                    geometry.line(paint(), round = true),
                )
            }
        }

        return masks.layers()
    }

    private companion object {
        const val HOURS = 24f
        const val FULL_CIRCLE = 360f
        const val START_DEGREES = -90f
        const val PAST_ALPHA = 100
        const val OPAQUE = 255

        const val RING_STROKE = 0.075f
        const val PROGRESS_STROKE = 0.07f
        const val RING_MARKER_HOLE = 1.05f
        const val RING_MARKER_DOT = 0.7f

        /** A ring part shorter than this many strokes would only be a stub by the "now" dot. */
        const val STUB_STROKES = 1.5f

        /** Dp the bar is thinner than its box, split over both sides. */
        const val BAR_INSET_DP = 6f
        const val BAR_MIN_THICKNESS_DP = 4f
        const val BAR_GAP_DP = 2f
        const val MARKER_WIDTH_DP = 3f
        const val MARKER_HOLE_DP = 2f
    }

    /** The four mask layers of one drawing, each null until something is drawn on it. */
    private enum class Layer { TRACK, ON, OFF, MARKER }

    private class Masks(width: Int, height: Int) {
        private val bitmaps = Layer.entries.associateWith {
            createBitmap(width, height, Bitmap.Config.ALPHA_8)
        }
        private val used = mutableSetOf<Layer>()

        fun draw(layer: Layer, block: (Canvas) -> Unit) {
            used += layer
            block(Canvas(bitmaps.getValue(layer)))
        }

        /** Cuts [block]'s shape out of both colour layers, round a marker. */
        fun clearColours(block: (Canvas) -> Unit) {
            listOf(Layer.ON, Layer.OFF).forEach { block(Canvas(bitmaps.getValue(it))) }
        }

        fun layers() = TimelineLayers(
            track = bitmap(Layer.TRACK),
            on = bitmap(Layer.ON),
            off = bitmap(Layer.OFF),
            text = null,
            marker = bitmap(Layer.MARKER),
        )

        private fun bitmap(layer: Layer) = bitmaps.getValue(layer).takeIf { layer in used }
    }

    /** A run of equal slots: [startHour] to [endHour] with power off or on. */
    private class Run(val startHour: Float, val endHour: Float, val off: Boolean)

    private inner class BarGeometry(widthPx: Int, heightPx: Int, val vertical: Boolean) {
        val length = (if (vertical) heightPx else widthPx).toFloat()
        val cross = (if (vertical) widthPx else heightPx).toFloat()
        val thickness = (cross - BAR_INSET_DP * density)
            .coerceAtLeast(BAR_MIN_THICKNESS_DP * density)
        val radius = thickness / 2
        val gap = BAR_GAP_DP * density

        private val offset = (cross - thickness) / 2

        fun rect(from: Float, to: Float) = if (vertical) {
            RectF(offset, from, offset + thickness, to)
        } else {
            RectF(from, offset, to, offset + thickness)
        }

        /** The part of the box before [position] along the bar. */
        fun before(position: Float) =
            if (vertical) RectF(0f, 0f, cross, position) else RectF(0f, 0f, position, cross)

        fun after(position: Float) =
            if (vertical) RectF(0f, position, cross, length) else RectF(position, 0f, length, cross)
    }

    private class RingGeometry(sizePx: Int, strokeShare: Float, inset: Float = 0f) {
        val stroke = sizePx * strokeShare
        val center = sizePx / 2f
        val radius = if (inset > 0f) center - stroke / 2 - inset else center - stroke * 1.1f
        val oval = RectF(center - radius, center - radius, center + radius, center + radius)

        fun line(paint: Paint, round: Boolean): Paint = paint.apply {
            style = Paint.Style.STROKE
            strokeWidth = stroke
            strokeCap = if (round) Paint.Cap.ROUND else Paint.Cap.BUTT
        }
    }

    private fun degrees(radians: Float) = Math.toDegrees(radians.toDouble()).toFloat()

    private fun paint(alpha: Int = OPAQUE) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.alpha = alpha
    }

    private fun eraser() = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    }

    private fun runs(day: DaySlots): List<Run> {
        val runs = mutableListOf<Run>()
        var start = 0

        for (slot in 1..day.off.size) {
            if (slot == day.off.size || day.off[slot] != day.off[start]) {
                runs += Run(start / 2f, slot / 2f, day.off[start])
                start = slot
            }
        }

        return runs
    }

    private fun drawBarRun(masks: Masks, geometry: BarGeometry, run: Run, nowPosition: Float?) {
        val from = run.startHour / HOURS * geometry.length
        val to = run.endHour / HOURS * geometry.length
        val rect = geometry.rect(
            from + if (run.startHour > 0) geometry.gap / 2 else 0f,
            to - if (run.endHour < HOURS) geometry.gap / 2 else 0f,
        )
        val radius = geometry.radius

        masks.draw(if (run.off) Layer.OFF else Layer.ON) { canvas ->
            if (nowPosition == null) {
                canvas.drawRoundRect(rect, radius, radius, paint())
                return@draw
            }

            val start = if (geometry.vertical) rect.top else rect.left
            val end = if (geometry.vertical) rect.bottom else rect.right
            val past = (nowPosition - start).coerceIn(0f, end - start)

            // A past or future part shorter than the bar is thick would be a stub by the marker.
            if (past >= geometry.thickness) {
                drawClipped(canvas, geometry.before(nowPosition)) {
                    canvas.drawRoundRect(rect, radius, radius, paint(PAST_ALPHA))
                }
            }
            if (end - start - past >= geometry.thickness) {
                drawClipped(canvas, geometry.after(nowPosition)) {
                    canvas.drawRoundRect(rect, radius, radius, paint())
                }
            }
        }
    }

    private fun drawBarMarker(masks: Masks, geometry: BarGeometry, position: Float) {
        val half = MARKER_WIDTH_DP * density / 2
        val hole = MARKER_HOLE_DP * density
        val cross = geometry.cross
        val marker = if (geometry.vertical) {
            RectF(0f, position - half, cross, position + half)
        } else {
            RectF(position - half, 0f, position + half, cross)
        }
        val cut = if (geometry.vertical) {
            RectF(0f, position - half - hole, cross, position + half + hole)
        } else {
            RectF(position - half - hole, 0f, position + half + hole, cross)
        }

        masks.clearColours { it.drawRect(cut, eraser()) }
        masks.draw(Layer.MARKER) { it.drawRoundRect(marker, half, half, paint()) }
    }

    private fun drawRingRun(
        masks: Masks,
        geometry: RingGeometry,
        run: Run,
        nowDegrees: Float?,
    ) {
        val capDegrees = degrees((geometry.stroke / 2 + density) / geometry.radius)
        val start = run.startHour / HOURS * FULL_CIRCLE + START_DEGREES + capDegrees
        val sweep = (run.endHour - run.startHour) / HOURS * FULL_CIRCLE - 2 * capDegrees
        if (sweep <= 0) return

        // A past or future part shorter than this would show as a stub next to the "now" dot.
        val minDegrees = degrees(STUB_STROKES * geometry.stroke / geometry.radius)
        val line = { alpha: Int -> geometry.line(paint(alpha), round = true) }
        val wedge = nowDegrees?.let { wedge(geometry, it) }

        masks.draw(if (run.off) Layer.OFF else Layer.ON) { canvas ->
            if (nowDegrees == null || wedge == null) {
                canvas.drawArc(geometry.oval, start, sweep, false, line(OPAQUE))
                return@draw
            }

            val past = (nowDegrees - start).coerceIn(0f, sweep)

            if (past >= minDegrees) {
                canvas.save()
                canvas.clipPath(wedge)
                canvas.drawArc(geometry.oval, start, sweep, false, line(PAST_ALPHA))
                canvas.restore()
            }
            if (sweep - past >= minDegrees) {
                canvas.save()
                canvas.clipOutPath(wedge)
                canvas.drawArc(geometry.oval, start, sweep, false, line(OPAQUE))
                canvas.restore()
            }
        }
    }

    /** The part of the dial between 00:00 and [nowDegrees]. */
    private fun wedge(geometry: RingGeometry, nowDegrees: Float) = Path().apply {
        val size = geometry.center * 2

        moveTo(geometry.center, geometry.center)
        arcTo(RectF(0f, 0f, size, size), START_DEGREES, nowDegrees - START_DEGREES)
        close()
    }

    private fun drawRingMarker(masks: Masks, geometry: RingGeometry, nowDegrees: Float) {
        val radians = Math.toRadians(nowDegrees.toDouble())
        val x = geometry.center + geometry.radius * cos(radians).toFloat()
        val y = geometry.center + geometry.radius * sin(radians).toFloat()

        masks.clearColours { it.drawCircle(x, y, geometry.stroke * RING_MARKER_HOLE, eraser()) }
        masks.draw(Layer.MARKER) {
            it.drawCircle(x, y, geometry.stroke * RING_MARKER_DOT, paint())
        }
    }

    private fun drawClipped(canvas: Canvas, clip: RectF, block: () -> Unit) {
        canvas.save()
        canvas.clipRect(clip)
        block()
        canvas.restore()
    }
}
