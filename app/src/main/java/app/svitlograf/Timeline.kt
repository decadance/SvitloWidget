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

    private val dimXfer = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    private val clearXfer = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val scaleHours = intArrayOf(0, 6, 12, 18, 24)
    private val scaleLabels = arrayOf("00", "06", "12", "18", "24")

    private val regularTypeface: Typeface by lazy {
        Typeface.create("google-sans-text", Typeface.NORMAL)
    }
    private val mediumTypeface: Typeface by lazy {
        if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(regularTypeface, 500, false)
        else Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }

    private class Paints {
        val solid = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 255 }
        val text = Paint(Paint.ANTI_ALIAS_FLAG)
        val emptyText = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; alpha = 200 }
        val dim = Paint().apply { xfermode = dimXfer; alpha = 95 }
        val clear = Paint().apply { xfermode = clearXfer }
        val rect = RectF()
    }

    private val localPaints = object : ThreadLocal<Paints>() {
        override fun initialValue() = Paints()
    }

    private data class CacheKey(
        val w: Int, val h: Int, val dBits: Int, val todaySig: String?, val tomorrowSig: String?,
        val nowMin: Int, val showTomorrow: Boolean, val showLabels: Boolean, val showScale: Boolean,
        val lToday: String, val lTomorrow: String, val lNoSched: String, val barBits: Int,
    )

    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<CacheKey, TimelineLayers>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<CacheKey, TimelineLayers>?): Boolean = size > 12
    }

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
        val nowMin = now.hour * 60 + now.minute
        val key = CacheKey(
            w, h, java.lang.Float.floatToRawIntBits(d), today?.signature,
            if (showTomorrow) tomorrow?.signature else null, nowMin,
            showTomorrow, showLabels, showScale,
            if (showLabels) labels.today else "",
            if (showLabels && showTomorrow) labels.tomorrow else "",
            if (today == null || (showTomorrow && tomorrow == null)) labels.noSchedule else "",
            java.lang.Float.floatToRawIntBits(barDp),
        )
        synchronized(cacheLock) { cache[key] }?.let { return it }

        val lTrack = Layer(w, h); val lOn = Layer(w, h); val lOff = Layer(w, h)
        val lText = Layer(w, h); val lMarker = Layer(w, h)

        val ps = localPaints.get()!!
        val solid = ps.solid
        val text = ps.text.apply {
            textSize = 12.5f * d; typeface = mediumTypeface; alpha = 255; textAlign = Paint.Align.LEFT
        }
        val emptyText = if (today == null || (showTomorrow && tomorrow == null)) {
            ps.emptyText.apply { textSize = 11 * d; typeface = mediumTypeface }
        } else null
        val rect = ps.rect
        // The label column is as wide as the longest label, so narrow widgets keep room for the bars.
        val labelW = if (showLabels) {
            maxOf(text.measureText(labels.today), if (showTomorrow) text.measureText(labels.tomorrow) else 0f) + 10 * d
        } else 0f
        val left = labelW
        val right = w - 1 * d
        val span = right - left
        val halfGap = 1.5f * d
        val r = barH / 2
        val nowX = left + span * nowMin / (24f * 60)
        val slotStep = span / SLOTS

        fun row(top: Float, day: DaySlots?, name: String, isToday: Boolean) {
            if (showLabels) lText.canvas().drawText(name, 0f, top + barH / 2 + text.textSize * 0.35f, text)
            if (day == null) {
                rect.set(left, top, right, top + barH)
                lTrack.canvas().drawRoundRect(rect, r, r, solid)
                val et = emptyText!!
                lText.canvas().drawText(labels.noSchedule, (left + right) / 2, top + barH / 2 + et.textSize * 0.35f, et)
                return
            }
            val off = day.off
            var i = 0
            while (i < SLOTS) {
                val curOff = off[i]
                var j = i + 1
                while (j < SLOTS && off[j] == curOff) j++
                val s = left + slotStep * i + if (i == 0) 0f else halfGap
                val e = left + slotStep * j - if (j == SLOTS) 0f else halfGap
                val segW = e - s
                if (segW > 0.5f) {
                    val c = if (curOff) lOff.canvas() else lOn.canvas()
                    val cr = minOf(r, segW / 2)
                    rect.set(s, top, e, top + barH)
                    c.drawRoundRect(rect, cr, cr, solid)
                }
                i = j
            }
            if (isToday) {
                // Dim what is already past, and cut a notch around the "now" marker.
                val cOn = lOn.canvasIfCreated()
                val cOff = lOff.canvasIfCreated()
                if (cOn != null || cOff != null) {
                    val dim = ps.dim
                    val clear = ps.clear
                    val notchL = nowX - 3.5f * d
                    val notchR = nowX + 3.5f * d
                    val notchT = top - pad
                    val notchB = top + barH + pad
                    if (cOn != null) {
                        cOn.drawRect(left, top, nowX, top + barH, dim)
                        cOn.drawRect(notchL, notchT, notchR, notchB, clear)
                    }
                    if (cOff != null) {
                        cOff.drawRect(left, top, nowX, top + barH, dim)
                        cOff.drawRect(notchL, notchT, notchR, notchB, clear)
                    }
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
            text.textSize = 10.5f * d
            text.alpha = 170
            text.typeface = regularTypeface
            val baseY = top + barH + pad + text.textSize
            val cText = lText.canvas()
            for (idx in scaleHours.indices) {
                val hh = scaleHours[idx]
                text.textAlign = when (hh) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                cText.drawText(scaleLabels[idx], left + span * hh / 24f, baseY, text)
            }
        }
        val result = TimelineLayers(lTrack.bitmap, lOn.bitmap, lOff.bitmap, lText.bitmap, lMarker.bitmap)
        synchronized(cacheLock) { cache[key] = result }
        return result
    }
}
