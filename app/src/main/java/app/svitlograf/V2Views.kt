package app.svitlograf

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Shared bits of the 2.0 screens and widgets. */
object V2 {
    /** Runs of equal slots as (startHour, endHour, off). */
    fun runs(day: DaySlots): List<Triple<Float, Float, Boolean>> {
        val out = mutableListOf<Triple<Float, Float, Boolean>>()
        var start = 0
        for (i in 1..day.off.size) {
            if (i == day.off.size || day.off[i] != day.off[start]) {
                out += Triple(start / 2f, i / 2f, day.off[start]); start = i
            }
        }
        return out
    }

    /** When the current on/off stretch began; null when it began before the known data. */
    fun stretchStart(days: List<DaySlots>, now: LocalDateTime): LocalDateTime? {
        val today = days.firstOrNull { it.date == now.toLocalDate() } ?: return null
        val idx = Logic.slotIndex(now)
        val state = today.off[idx]
        var i = idx
        while (i > 0 && today.off[i - 1] == state) i--
        if (i > 0) return Logic.slotStart(today.date, i)
        val prev = days.firstOrNull { it.date == today.date.minusDays(1) } ?: return null
        var j = prev.off.size
        while (j > 0 && prev.off[j - 1] == state) j--
        return if (j == 0) null else Logic.slotStart(prev.date, j)
    }

    /**
     * [days] plus yesterday from a small cache, so a stretch that began before midnight still has a start.
     * Each day seen is kept for two days.
     */
    fun withYesterday(ctx: Context, region: String?, group: String?, days: List<DaySlots>, now: LocalDateTime): List<DaySlots> {
        if (region == null || group == null) return days
        val sp = ctx.getSharedPreferences("v2_days", Context.MODE_PRIVATE)
        val today = now.toLocalDate()
        val yesterday = today.minusDays(1)
        val todayStr = today.toString()
        val yesterdayStr = yesterday.toString()
        val tomorrowStr = today.plusDays(1).toString()
        val prefix = "$region|$group|"
        var ed: android.content.SharedPreferences.Editor? = null
        var hasYesterday = false
        for (i in days.indices) {
            val d = days[i]
            if (d.date == yesterday) hasYesterday = true
            val ds = if (d.date == today) todayStr else if (d.date == yesterday) yesterdayStr else continue
            val k = prefix + ds
            val sig = d.signature
            if (sp.getString(k, null) != sig) {
                (ed ?: sp.edit().also { ed = it }).putString(k, sig)
            }
        }
        for (k in sp.all.keys) {
            val tail = k.substringAfterLast('|')
            if (tail != todayStr && tail != yesterdayStr && tail != tomorrowStr) {
                (ed ?: sp.edit().also { ed = it }).remove(k)
            }
        }
        ed?.apply()
        if (hasYesterday) return days
        val sig = sp.getString(prefix + yesterdayStr, null)?.takeIf { it.length == SLOTS } ?: return days
        return listOf(DaySlots(yesterday, BooleanArray(sig.length) { sig[it] == '1' })) + days
    }

    /** "1:44" — hours and minutes left, rounded up to the minute. */
    fun hm(ms: Long): String {
        val m = ((ms + 59_999) / 60_000).coerceAtLeast(0)
        val h = m / 60
        val mm = (m % 60).toInt()
        return StringBuilder(6).append(h).append(':').append(('0'.code + mm / 10).toChar()).append(('0'.code + mm % 10).toChar()).toString()
    }

    fun offMinutes(day: DaySlots?) = day?.off?.count { it }?.times(30) ?: 0

    fun nowHours(now: LocalDateTime) = now.hour + now.minute / 60f + now.second / 3600f

    fun cookie(path: Path, cx: Float, cy: Float, r: Float, lobes: Int = 9, depth: Float = 0.085f) {
        path.reset()
        val steps = 180
        for (i in 0..steps) {
            val t = i.toFloat() / steps * 2 * PI.toFloat()
            val rr = r * (1 - depth + depth * cos(lobes * t))
            val x = cx + rr * cos(t); val y = cy + rr * sin(t)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
    }

    fun bolt(path: Path, cx: Float, cy: Float, size: Float) {
        // 24-unit bolt centred on (12, 12)
        val k = size / 24f
        fun x(v: Float) = cx + (v - 12) * k
        fun y(v: Float) = cy + (v - 12) * k
        path.reset()
        path.moveTo(x(13f), y(2f)); path.lineTo(x(5f), y(13.5f)); path.lineTo(x(11f), y(13.5f))
        path.lineTo(x(10f), y(22f)); path.lineTo(x(18.5f), y(10f)); path.lineTo(x(12.5f), y(10f)); path.close()
    }

    private val sansBase: Typeface by lazy { Typeface.create("google-sans", Typeface.NORMAL) }
    private val sansCache = java.util.concurrent.ConcurrentHashMap<Int, Typeface>()
    internal val hours4 = intArrayOf(0, 6, 12, 18)
    internal val labels4 = arrayOf("00", "06", "12", "18")
    internal val hours5 = intArrayOf(0, 6, 12, 18, 24)
    internal val labels5 = arrayOf("00", "06", "12", "18", "24")
    internal val hourColons = Array(25) { if (it == 24) "24:00" else formatHm(it, 0) }

    fun sans(weight: Int): Typeface = sansCache.getOrPut(weight) {
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(sansBase, weight, false)
        else Typeface.create("sans-serif", if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }
}

private fun View.dp(v: Float) = v * resources.displayMetrics.density
private fun View.sp(v: Float) = v * resources.displayMetrics.scaledDensity

/** M3 Expressive "cookie" shape with a bolt (crossed out when the power is off). */
class CookieView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var shapeColor = 0; var glyphColor = 0; var off = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cookiePath = Path()
    private val boltPath = Path()
    private var cachedW = -1; private var cachedH = -1

    fun set(shape: Int, glyph: Int, off: Boolean) { shapeColor = shape; glyphColor = glyph; this.off = off; invalidate() }

    override fun onDraw(c: Canvas) {
        val w = width; val h = height
        val s = minOf(w, h).toFloat()
        val cx = w / 2f; val cy = h / 2f
        if (w != cachedW || h != cachedH) {
            cachedW = w; cachedH = h
            V2.cookie(cookiePath, cx, cy, s / 2)
            V2.bolt(boltPath, cx, cy, s * 0.52f)
        }
        p.style = Paint.Style.FILL; p.color = shapeColor
        c.drawPath(cookiePath, p)
        p.color = glyphColor
        c.drawPath(boltPath, p)
        if (off) {
            p.style = Paint.Style.STROKE; p.strokeWidth = s * 0.07f; p.strokeCap = Paint.Cap.ROUND
            c.drawLine(cx - s * 0.24f, cy - s * 0.24f, cx + s * 0.24f, cy + s * 0.24f, p)
        }
    }
}

/** Wavy progress (Expressive): a moving wave for the part gone, a flat track for the rest. */
class WavyBar @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var fraction = 0f; var color = 0; var trackColor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()

    fun set(fraction: Float, color: Int, track: Int) { this.fraction = fraction.coerceIn(0f, 1f); this.color = color; trackColor = track; invalidate() }

    override fun onDraw(c: Canvas) {
        val stroke = dp(5f); val amp = dp(3.5f); val wl = dp(36f)
        val left = stroke; val right = width - stroke; val cy = height / 2f
        val end = left + (right - left) * fraction
        val phase = (SystemClock.uptimeMillis() % 2400) / 2400f * 2 * PI.toFloat()
        p.strokeWidth = stroke
        if (end < right - stroke * 2) {
            p.color = trackColor
            c.drawLine(minOf(end + stroke * 2, right), cy, right, cy, p)
        }
        if (end > left) {
            path.reset()
            val step = dp(2f)
            val k = (2.0 * PI / wl).toFloat()
            var x = left
            path.moveTo(x, cy + amp * sin(-phase))
            x += step
            while (x < end) {
                path.lineTo(x, cy + amp * sin((x - left) * k - phase))
                x += step
            }
            path.lineTo(end, cy + amp * sin((end - left) * k - phase))
            p.color = color
            c.drawPath(path, p)
        }
        if (isShown && fraction in 0.001f..0.999f) postInvalidateDelayed(66)
    }
}

/** The whole day on a ring: outages, hours, a hand at "now" and two lines of text in the middle. */
class DialView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var day: DaySlots? = null; var nowH: Float? = null
    var onColor = 0; var offColor = 0; var trackColor = 0; var textColor = 0; var handColor = 0; var bgColor = 0
    var center = ""; var sub = ""
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val oval = RectF()

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val size = minOf(width, height).toFloat()
        val cx = width / 2f; val cy = height / 2f
        val stroke = size * 0.11f
        val r = size / 2 - stroke / 2 - dp(6f)
        oval.set(cx - r, cy - r, cx + r, cy + r)
        p.style = Paint.Style.STROKE; p.strokeWidth = stroke; p.strokeCap = Paint.Cap.BUTT
        p.color = trackColor
        c.drawOval(oval, p)
        val gapDeg = 1.4f
        val d = day
        if (d != null) {
            val offArr = d.off
            val degPerSlot = 360f / SLOTS
            var i = 0
            while (i < SLOTS) {
                val isOff = offArr[i]
                var j = i + 1
                while (j < SLOTS && offArr[j] == isOff) j++
                p.color = if (isOff) offColor else onColor
                p.alpha = 255
                c.drawArc(oval, i * degPerSlot - 90f + gapDeg / 2, (j - i) * degPerSlot - gapDeg, false, p)
                i = j
            }
        }
        t.color = textColor; t.textSize = sp(12f); t.typeface = V2.sans(600)
        val rr = r - stroke / 2 - dp(14f)
        val ty = t.textSize / 3
        for (k in V2.hours4.indices) {
            val ang = V2.hours4[k] / 24.0 * 2 * PI - PI / 2
            c.drawText(V2.labels4[k], cx + (rr * cos(ang)).toFloat(), cy + (rr * sin(ang)).toFloat() + ty, t)
        }
        nowH?.let { h ->
            val ang = h / 24.0 * 2 * PI - PI / 2
            val tip = r + stroke / 2 - dp(2f)
            val x = cx + (tip * cos(ang)).toFloat(); val y = cy + (tip * sin(ang)).toFloat()
            p.color = handColor; p.strokeWidth = dp(4f); p.strokeCap = Paint.Cap.ROUND
            c.drawLine(cx, cy, x, y, p)
            p.style = Paint.Style.FILL
            p.color = bgColor; c.drawCircle(x, y, dp(10f), p)
            p.color = handColor; c.drawCircle(x, y, dp(7f), p)
            c.drawCircle(cx, cy, dp(5f), p)
        }
        t.color = handColor; t.textSize = sp(26f); t.typeface = V2.sans(700)
        c.drawText(center, cx, cy + size * 0.16f, t)
        t.color = textColor; t.textSize = sp(12.5f); t.typeface = V2.sans(500)
        c.drawText(sub, cx, cy + size * 0.16f + sp(18f), t)
    }
}

/** Day bars: one rounded segment per stretch, optional labels on the left and an hour scale below. */
class DayBarsView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    class Row(val label: String, val day: DaySlots?, val nowH: Float?)
    var rows: List<Row> = emptyList(); var empty = ""
    var onColor = 0; var offColor = 0; var trackColor = 0; var textColor = 0; var handColor = 0
    var barDp = 28f; var showLabels = true; var showScale = true
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    private fun rowGap() = dp(10f)
    private fun scaleH() = if (showScale) dp(20f) else 0f

    override fun onMeasure(w: Int, h: Int) {
        val n = rows.size.coerceAtLeast(1)
        val hh = n * dp(barDp) + (n - 1) * rowGap() + scaleH()
        setMeasuredDimension(MeasureSpec.getSize(w), hh.toInt() + 1)
    }

    override fun onDraw(c: Canvas) {
        t.textSize = sp(14f); t.typeface = V2.sans(600); t.color = textColor
        var maxLabel = 0f
        if (showLabels) {
            for (i in rows.indices) {
                val w = t.measureText(rows[i].label)
                if (w > maxLabel) maxLabel = w
            }
        }
        val labelW = if (showLabels) maxLabel + dp(12f) else 0f
        val left = labelW; val right = width.toFloat(); val span = right - left
        val bar = dp(barDp); val rad = minOf(dp(8f), bar / 2); val halfGap = dp(1f)
        val gap = rowGap()
        val slotStep = span / SLOTS
        for (ri in rows.indices) {
            val row = rows[ri]
            val top = ri * (bar + gap)
            if (showLabels) { t.textAlign = Paint.Align.LEFT; t.color = textColor; c.drawText(row.label, 0f, top + bar / 2 + t.textSize / 3, t) }
            val d = row.day
            if (d == null) {
                p.color = trackColor; rect.set(left, top, right, top + bar); c.drawRoundRect(rect, rad, rad, p)
                t.textAlign = Paint.Align.CENTER; t.textSize = sp(12f); t.typeface = V2.sans(500)
                c.drawText(empty, left + span / 2, top + bar / 2 + t.textSize / 3, t)
                t.textSize = sp(14f); t.typeface = V2.sans(600)
                continue
            }
            val offArr = d.off
            val nh = row.nowH
            var i = 0
            while (i < SLOTS) {
                val isOff = offArr[i]
                var j = i + 1
                while (j < SLOTS && offArr[j] == isOff) j++
                val x0 = left + i * slotStep + if (i > 0) halfGap else 0f
                val x1 = left + j * slotStep - if (j < SLOTS) halfGap else 0f
                p.color = if (isOff) offColor else onColor
                p.alpha = if (nh != null && j * 0.5f <= nh) 110 else 255
                rect.set(x0, top, x1, top + bar)
                c.drawRoundRect(rect, rad, rad, p)
                i = j
            }
            p.alpha = 255
            if (nh != null) {
                val x = left + nh / 24f * span
                p.color = handColor
                val hw = dp(1.5f); val ov = dp(3f)
                rect.set(x - hw, top - ov, x + hw, top + bar + ov)
                c.drawRoundRect(rect, hw, hw, p)
            }
        }
        if (showScale) {
            t.textSize = sp(11f); t.typeface = V2.sans(500); t.color = textColor
            val y = rows.size * (bar + gap) - gap + dp(16f)
            for (k in V2.hours5.indices) {
                val h = V2.hours5[k]
                t.textAlign = when (h) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                c.drawText(V2.labels5[k], left + h / 24f * span, y, t)
            }
        }
    }
}

/** One day as a vertical timeline: an hour grid with a card per stretch and a "now" line. */
class DayScheduleView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    class Block(val from: Float, val to: Float, val off: Boolean, val time: String, val label: String)
    /** The stretch where SvitloBot's fact differs from the schedule (up to now): hatched in the actual state's colour. */
    class Fact(val from: Float, val to: Float, val off: Boolean, val label: String)
    var blocks: List<Block> = emptyList(); var nowH: Float? = null; var nowLabel = ""
    var fact: Fact? = null
    var onColor = 0; var offColor = 0; var onBg = 0; var offBg = 0; var onFg = 0; var offFg = 0
    var gridColor = 0; var textColor = 0; var handColor = 0; var bgColor = 0
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clipPath = Path()

    private fun hourH() = dp(46f)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (24 * hourH() + dp(16f)).toInt())

    override fun onDraw(c: Canvas) {
        val hh = hourH(); val top0 = dp(8f)
        fun y(h: Float) = top0 + h * hh
        t.typeface = V2.sans(600); t.textSize = minOf(sp(12f), dp(16f)); t.color = textColor; t.textAlign = Paint.Align.LEFT
        val barL = maxOf(dp(48f), t.measureText("00:00") + dp(10f))
        val cardL = barL + dp(24f); val right = width.toFloat()
        val markerY = nowH?.let { y(it) }
        // At a block boundary the floating time would cover the interval or its status.
        // Move the clock into the gutter and leave the text column clear in that case.
        val inGutter = markerY != null && (markerY < dp(32f) || blocks.any {
            markerY >= y(it.from) && markerY <= minOf(y(it.to), y(it.from) + dp(68f)) + dp(28f)
        } || fact != null)
        p.color = gridColor; p.strokeWidth = dp(1f)
        val ty = t.textSize / 3
        for (h in 0..24) {
            val yy = top0 + h * hh
            if (!inGutter || kotlin.math.abs(yy - (markerY ?: 0f)) > dp(23f))
                c.drawText(V2.hourColons[h], 0f, yy + ty, t)
            c.drawLine(barL, yy, right, yy, p)
        }
        val pad2 = dp(2f); val barW = dp(14f); val r7 = dp(7f); val r20 = dp(20f)
        val h18 = dp(18f); val x16 = cardL + dp(16f)
        val available = (right - x16 - dp(10f)).coerceAtLeast(1f)
        fun fitted(text: String, size: Float) {
            t.textSize = size
            val width = t.measureText(text)
            if (width > available) t.textSize = size * available / width
        }
        val sp16 = sp(16f); val sp13 = sp(13f); val d12 = dp(12f); val d16 = dp(16f)
        val bold = V2.sans(700); val med = V2.sans(500)
        for (bi in blocks.indices) {
            val b = blocks[bi]
            val a = y(b.from) + pad2; val e = y(b.to) - pad2
            p.color = if (b.off) offColor else onColor
            rect.set(barL, a, barL + barW, e); c.drawRoundRect(rect, r7, r7, p)
            p.color = if (b.off) offBg else onBg
            rect.set(cardL, a, right, e); c.drawRoundRect(rect, r20, r20, p)
            val h = e - a
            t.color = if (b.off) offFg else onFg
            if (h >= d16 + sp16 + sp13 * 1.4f) {
                t.typeface = bold
                fitted(b.time, sp16)
                c.drawText(b.time, x16, a + d12 + sp16, t)
                t.typeface = med
                fitted(b.label, sp13)
                c.drawText(b.label, x16, a + d16 + sp16 + sp13 + pad2, t)
            } else if (h >= h18) {
                t.textSize = minOf(sp13, h * .75f); t.typeface = bold
                val summary = b.time + "  ·  " + b.label.substringAfter("· ")
                val line = if (t.measureText(summary) <= available) summary else b.time
                fitted(line, t.textSize)
                c.drawText(line, x16, a + h / 2 + t.textSize / 3, t)
            }
        }
        fact?.let { dv ->
            val a = y(dv.from) + pad2; val e = maxOf(y(dv.to) - pad2, a + dp(8f))
            rect.set(cardL, a, right, e)
            val boxH = rect.height()
            val boxW = rect.width()
            val save = c.save()
            clipPath.reset(); clipPath.addRoundRect(rect, r20, r20, Path.Direction.CW)
            c.clipPath(clipPath)
            p.style = Paint.Style.FILL
            p.color = if (dv.off) offBg else onBg; c.drawRect(rect, p)
            p.color = if (dv.off) offColor else onColor; p.alpha = 70; p.strokeWidth = dp(6f)
            var x = rect.left - boxH
            val step = dp(16f)
            while (x < rect.right) { c.drawLine(x, rect.bottom, x + boxH, rect.top, p); x += step }
            p.alpha = 255
            c.restoreToCount(save)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(2f); p.color = if (dv.off) offColor else onColor
            val d1 = dp(1f)
            rect.set(cardL + d1, a + d1, right - d1, e - d1)
            c.drawRoundRect(rect, dp(19f), dp(19f), p)
            p.style = Paint.Style.FILL
            // The bar on the left too: the actual state, not the schedule.
            rect.set(barL, a, barL + barW, e)
            c.drawRoundRect(rect, r7, r7, p)
            t.textSize = sp13; t.typeface = bold; t.color = if (dv.off) offFg else onFg
            val maxW = boxW - dp(32f)
            var label = dv.label
            while (label.length > 4 && t.measureText(label) > maxW) label = label.dropLast(2).trimEnd() + "…"
            if (boxH >= dp(26f)) c.drawText(label, x16, a + minOf(boxH / 2 + sp13 / 3, dp(14f) + sp13), t)
        }
        markerY?.let { yy ->
            p.color = handColor; p.strokeWidth = dp(3f)
            c.drawLine(barL - dp(8f), yy, if (inGutter) cardL else right, yy, p)
            p.style = Paint.Style.FILL
            t.typeface = bold
            t.textSize = minOf(sp(12f), dp(15f))
            val label = if (inGutter) nowLabel.substringAfterLast(' ') else nowLabel
            val half = t.textSize / 2 + dp(5f)
            if (inGutter) {
                val mid = yy.coerceIn(half, height - half)
                rect.set(0f, mid - half, barL + dp(4f), mid + half)
                t.textAlign = Paint.Align.CENTER
            } else {
                p.color = bgColor; c.drawCircle(barL - dp(7f), yy, dp(9f), p)
                p.color = handColor; c.drawCircle(barL - dp(7f), yy, dp(6f), p)
                rect.set(right - t.measureText(label) - dp(16f), yy - 2 * half - dp(4f), right, yy - dp(4f))
            }
            c.drawRoundRect(rect, dp(8f), dp(8f), p)
            t.color = bgColor
            c.drawText(label, if (inGutter) rect.centerX() else rect.left + dp(8f), rect.centerY() - (t.ascent() + t.descent()) / 2, t)
        }
    }
}
