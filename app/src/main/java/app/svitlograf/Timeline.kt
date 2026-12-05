package app.svitlograf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.createBitmap
import java.time.LocalDateTime
import java.util.Locale

/**
 * The timeline is drawn as alpha-only masks, one per colour role. The widget layout tints each
 * mask from theme resources, so the launcher resolves light/dark/dynamic colours itself and the
 * bitmap never has to be re-rendered when the system theme flips. Empty layers stay null to cut
 * RemoteViews IPC memory.
 */
class TimelineLayers(val track: Bitmap?, val on: Bitmap?, val off: Bitmap?, val text: Bitmap?, val marker: Bitmap?)

object Timeline {
    class Labels(val today: String, val tomorrow: String, val noSchedule: String)

    const val BAR_DP = 14f
    const val GAP_DP = 8f
    const val PAD_DP = 4f
    const val SCALE_DP = 15f

    /** Bitmap height in dp; WidgetFit uses it to plan the layout. */
    fun heightDp(rows: Int, showScale: Boolean, barDp: Float = BAR_DP) =
        2 * PAD_DP + rows * barDp + (rows - 1) * GAP_DP + if (showScale) SCALE_DP else 0f

    private class Layer(private val w: Int, private val h: Int) {
        var bitmap: Bitmap? = null
        private var c: Canvas? = null
        fun canvas(): Canvas {
            c?.let { return it }
            val b = createBitmap(w, h, Bitmap.Config.ALPHA_8)
            bitmap = b
            return Canvas(b).also { c = it }
        }
        fun canvasIfCreated(): Canvas? = c
    }

    fun render(
        widthPx: Int, density: Float, today: DaySlots?, tomorrow: DaySlots?, now: LocalDateTime,
        showTomorrow: Boolean, showLabels: Boolean, showScale: Boolean, labels: Labels,
        barDp: Float = BAR_DP,
    ): TimelineLayers {
        val d = density
        val barH = barDp * d
        val rowGap = GAP_DP * d
        val scaleH = if (showScale) SCALE_DP * d else 0f
        val pad = PAD_DP * d
        val rows = if (showTomorrow) 2 else 1
        val w = widthPx.coerceAtLeast(16)
        val h = (pad + rows * barH + (rows - 1) * rowGap + pad + scaleH).toInt()

        val lTrack = Layer(w, h); val lOn = Layer(w, h); val lOff = Layer(w, h)
        val lText = Layer(w, h); val lMarker = Layer(w, h)

        // Google Sans Text where the system has it (Pixel), Roboto elsewhere.
        val medium = if (android.os.Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.create("google-sans-text", Typeface.NORMAL), 500, false)
        } else Typeface.create("sans-serif-medium", Typeface.NORMAL)
        val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 255 }
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 12.5f * d; typeface = medium
        }
        val emptyText = Paint(text).apply { textSize = 11 * d; textAlign = Paint.Align.CENTER; alpha = 200 }
        val rect = RectF()
        // The label column is as wide as the longest label, so narrow widgets keep room for the bars.
        val labelW = if (showLabels) {
            maxOf(text.measureText(labels.today), if (showTomorrow) text.measureText(labels.tomorrow) else 0f) + 10 * d
        } else 0f
        val left = labelW
        val right = w - 1 * d
        val span = right - left
        val gap = 3 * d
        val r = barH / 2
        val nowX = left + span * (now.hour * 60 + now.minute) / (24f * 60)

        fun x(slot: Int) = left + span * slot / SLOTS

        fun row(top: Float, day: DaySlots?, name: String, isToday: Boolean) {
            if (showLabels) lText.canvas().drawText(name, 0f, top + barH / 2 + text.textSize * 0.35f, text)
            if (day == null) {
                rect.set(left, top, right, top + barH)
                lTrack.canvas().drawRoundRect(rect, r, r, solid)
                lText.canvas().drawText(labels.noSchedule, (left + right) / 2, top + barH / 2 + emptyText.textSize * 0.35f, emptyText)
                return
            }
            var i = 0
            while (i < SLOTS) {
                var j = i
                while (j < SLOTS && day.off[j] == day.off[i]) j++
                val s = x(i) + if (i == 0) 0f else gap / 2
                val e = x(j) - if (j == SLOTS) 0f else gap / 2
                if (e - s > 0.5f) {
                    val c = if (day.off[i]) lOff.canvas() else lOn.canvas()
                    val cr = minOf(r, (e - s) / 2)
                    rect.set(s, top, e, top + barH)
                    c.drawRoundRect(rect, cr, cr, solid)
                }
                i = j
            }
            if (isToday) {
                // Dim what is already past, and cut a notch around the "now" marker.
                val dim = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN); alpha = 95 }
                val clear = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
                for (layer in listOf(lOn, lOff)) {
                    val c = layer.canvasIfCreated() ?: continue
                    c.drawRect(left, top, nowX, top + barH, dim)
                    c.drawRect(nowX - 3.5f * d, top - pad, nowX + 3.5f * d, top + barH + pad, clear)
                }
                rect.set(nowX - 1.75f * d, top - pad + d, nowX + 1.75f * d, top + barH + pad - d)
                lMarker.canvas().drawRoundRect(rect, 2 * d, 2 * d, solid)
            }
        }

        var top = pad
        row(top, today, labels.today, true)
        if (showTomorrow) {
            top += barH + rowGap
            row(top, tomorrow, labels.tomorrow, false)
        }
        if (showScale) {
            val scale = Paint(text).apply { textSize = 10.5f * d; alpha = 170; typeface = Typeface.create("google-sans-text", Typeface.NORMAL) }
            val baseY = top + barH + pad + scale.textSize
            val cText = lText.canvas()
            for (hh in listOf(0, 6, 12, 18, 24)) {
                scale.textAlign = when (hh) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                cText.drawText("%02d".format(Locale.US, hh), left + span * hh / 24f, baseY, scale)
            }
        }
        return TimelineLayers(lTrack.bitmap, lOn.bitmap, lOff.bitmap, lText.bitmap, lMarker.bitmap)
    }
}
