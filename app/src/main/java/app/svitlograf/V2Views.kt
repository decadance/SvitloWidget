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
        val prefix = "$region|$group|"
        val keep = setOf(today.toString(), today.minusDays(1).toString())
        sp.edit().apply {
            days.filter { it.date.toString() in keep && sp.getString(prefix + it.date, null) != it.signature }.forEach { putString(prefix + it.date, it.signature) }
            sp.all.keys.filter { k -> k.substringAfterLast('|') !in keep && k.substringAfterLast('|') != today.plusDays(1).toString() }.forEach { remove(it) }
        }.apply()
        if (days.any { it.date == today.minusDays(1) }) return days
        val sig = sp.getString(prefix + today.minusDays(1), null)?.takeIf { it.length == SLOTS } ?: return days
        return listOf(DaySlots(today.minusDays(1), BooleanArray(sig.length) { sig[it] == '1' })) + days
    }

    /** "1:44" — hours and minutes left, rounded up to the minute. */
    fun hm(ms: Long): String {
        val m = ((ms + 59_999) / 60_000).coerceAtLeast(0)
        return "%d:%02d".format(java.util.Locale.US, m / 60, m % 60)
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

    fun sans(weight: Int): Typeface =
        if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.create("google-sans", Typeface.NORMAL), weight, false)
        else Typeface.create("sans-serif", if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
}

private fun View.dp(v: Float) = v * resources.displayMetrics.density
private fun View.sp(v: Float) = v * resources.displayMetrics.scaledDensity

/** M3 Expressive "cookie" shape with a bolt (crossed out when the power is off). */
class CookieView @JvmOverloads constructor(ctx: Context, attrs: AttributeSet? = null) : View(ctx, attrs) {
    var shapeColor = 0; var glyphColor = 0; var off = false
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    fun set(shape: Int, glyph: Int, off: Boolean) { shapeColor = shape; glyphColor = glyph; this.off = off; invalidate() }

    override fun onDraw(c: Canvas) {
        val s = minOf(width, height).toFloat()
        val cx = width / 2f; val cy = height / 2f
        V2.cookie(path, cx, cy, s / 2)
        p.style = Paint.Style.FILL; p.color = shapeColor
        c.drawPath(path, p)
        V2.bolt(path, cx, cy, s * 0.52f)
        p.color = glyphColor
        c.drawPath(path, p)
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
            var x = left
            while (x <= end) {
                val y = cy + amp * sin((x - left) / wl * 2 * PI.toFloat() - phase)
                if (x == left) path.moveTo(x, y) else path.lineTo(x, y)
                x += dp(1.5f)
            }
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

    override fun onMeasure(w: Int, h: Int) {
        val s = MeasureSpec.getSize(w)
        setMeasuredDimension(s, s)
    }

    override fun onDraw(c: Canvas) {
        val size = minOf(width, height).toFloat()
        val cx = width / 2f; val cy = height / 2f
        val stroke = size * 0.11f
        val r = size / 2 - stroke / 2 - dp(6f)
        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        p.style = Paint.Style.STROKE; p.strokeWidth = stroke; p.strokeCap = Paint.Cap.BUTT
        p.color = trackColor
        c.drawOval(oval, p)
        val gapDeg = 1.4f
        day?.let { d ->
            V2.runs(d).forEach { (a, b, off) ->
                p.color = if (off) offColor else onColor
                p.alpha = 255
                c.drawArc(oval, a / 24f * 360 - 90 + gapDeg / 2, (b - a) / 24f * 360 - gapDeg, false, p)
            }
        }
        t.color = textColor; t.textSize = sp(12f); t.typeface = V2.sans(600)
        listOf(0, 6, 12, 18).forEach { h ->
            val ang = h / 24.0 * 2 * PI - PI / 2
            val rr = r - stroke / 2 - dp(14f)
            c.drawText("%02d".format(h), cx + (rr * cos(ang)).toFloat(), cy + (rr * sin(ang)).toFloat() + t.textSize / 3, t)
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

    private fun rowGap() = dp(10f)
    private fun scaleH() = if (showScale) dp(20f) else 0f

    override fun onMeasure(w: Int, h: Int) {
        val n = rows.size.coerceAtLeast(1)
        val hh = n * dp(barDp) + (n - 1) * rowGap() + scaleH()
        setMeasuredDimension(MeasureSpec.getSize(w), hh.toInt() + 1)
    }

    override fun onDraw(c: Canvas) {
        t.textSize = sp(14f); t.typeface = V2.sans(600); t.color = textColor
        val labelW = if (showLabels) (rows.maxOfOrNull { t.measureText(it.label) } ?: 0f) + dp(12f) else 0f
        val left = labelW; val right = width.toFloat(); val span = right - left
        val bar = dp(barDp); val rad = minOf(dp(8f), bar / 2); val gap = dp(2f)
        rows.forEachIndexed { i, row ->
            val top = i * (bar + rowGap())
            if (showLabels) { t.textAlign = Paint.Align.LEFT; t.color = textColor; c.drawText(row.label, 0f, top + bar / 2 + t.textSize / 3, t) }
            val d = row.day
            if (d == null) {
                p.color = trackColor; c.drawRoundRect(RectF(left, top, right, top + bar), rad, rad, p)
                t.textAlign = Paint.Align.CENTER; t.textSize = sp(12f); t.typeface = V2.sans(500)
                c.drawText(empty, left + span / 2, top + bar / 2 + t.textSize / 3, t)
                t.textSize = sp(14f); t.typeface = V2.sans(600)
                return@forEachIndexed
            }
            V2.runs(d).forEach { (a, b, off) ->
                val x0 = left + a / 24f * span + if (a > 0) gap / 2 else 0f
                val x1 = left + b / 24f * span - if (b < 24) gap / 2 else 0f
                p.color = if (off) offColor else onColor
                p.alpha = if (row.nowH != null && b <= row.nowH) 110 else 255
                c.drawRoundRect(RectF(x0, top, x1, top + bar), rad, rad, p)
            }
            p.alpha = 255
            row.nowH?.let { h ->
                val x = left + h / 24f * span
                p.color = handColor
                c.drawRoundRect(RectF(x - dp(1.5f), top - dp(3f), x + dp(1.5f), top + bar + dp(3f)), dp(1.5f), dp(1.5f), p)
            }
        }
        if (showScale) {
            t.textSize = sp(11f); t.typeface = V2.sans(500); t.color = textColor
            val y = rows.size * (bar + rowGap()) - rowGap() + dp(16f)
            listOf(0, 6, 12, 18, 24).forEach { h ->
                t.textAlign = when (h) { 0 -> Paint.Align.LEFT; 24 -> Paint.Align.RIGHT; else -> Paint.Align.CENTER }
                c.drawText("%02d".format(h), left + h / 24f * span, y, t)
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

    private fun hourH() = dp(46f)

    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (24 * hourH() + dp(16f)).toInt())

    override fun onDraw(c: Canvas) {
        val hh = hourH(); val top0 = dp(8f)
        fun y(h: Float) = top0 + h * hh
        t.typeface = V2.sans(600); t.textSize = sp(12f); t.color = textColor; t.textAlign = Paint.Align.LEFT
        p.color = gridColor; p.strokeWidth = dp(1f)
        for (h in 0..24) {
            c.drawText("%02d:00".format(h), 0f, y(h.toFloat()) + t.textSize / 3, t)
            c.drawLine(dp(48f), y(h.toFloat()), width.toFloat(), y(h.toFloat()), p)
        }
        val barL = dp(48f); val cardL = dp(72f); val right = width.toFloat()
        blocks.forEach { b ->
            val a = y(b.from) + dp(2f); val e = y(b.to) - dp(2f)
            p.color = if (b.off) offColor else onColor
            c.drawRoundRect(RectF(barL, a, barL + dp(14f), e), dp(7f), dp(7f), p)
            p.color = if (b.off) offBg else onBg
            c.drawRoundRect(RectF(cardL, a, right, e), dp(20f), dp(20f), p)
            val h = e - a
            t.color = if (b.off) offFg else onFg
            if (h >= dp(52f)) {
                t.textSize = sp(16f); t.typeface = V2.sans(700); c.drawText(b.time, cardL + dp(16f), a + dp(12f) + t.textSize, t)
                t.textSize = sp(13f); t.typeface = V2.sans(500); c.drawText(b.label, cardL + dp(16f), a + dp(16f) + sp(16f) + t.textSize + dp(2f), t)
            } else if (h >= dp(18f)) {
                t.textSize = sp(13f); t.typeface = V2.sans(700)
                c.drawText(b.time + "  ·  " + b.label.substringAfter("· "), cardL + dp(16f), a + h / 2 + t.textSize / 3, t)
            }
        }
        fact?.let { dv ->
            val a = y(dv.from) + dp(2f); val e = maxOf(y(dv.to) - dp(2f), a + dp(8f))
            val box = RectF(cardL, a, right, e)
            val save = c.save()
            val clip = Path().apply { addRoundRect(box, dp(20f), dp(20f), Path.Direction.CW) }
            c.clipPath(clip)
            p.style = Paint.Style.FILL
            p.color = if (dv.off) offBg else onBg; c.drawRect(box, p)
            p.color = if (dv.off) offColor else onColor; p.alpha = 70; p.strokeWidth = dp(6f)
            var x = box.left - box.height()
            while (x < box.right) { c.drawLine(x, box.bottom, x + box.height(), box.top, p); x += dp(16f) }
            p.alpha = 255
            c.restoreToCount(save)
            p.style = Paint.Style.STROKE; p.strokeWidth = dp(2f); p.color = if (dv.off) offColor else onColor
            c.drawRoundRect(RectF(box.left + dp(1f), box.top + dp(1f), box.right - dp(1f), box.bottom - dp(1f)), dp(19f), dp(19f), p)
            p.style = Paint.Style.FILL
            // The bar on the left too: the actual state, not the schedule.
            c.drawRoundRect(RectF(barL, a, barL + dp(14f), e), dp(7f), dp(7f), p)
            t.textSize = sp(13f); t.typeface = V2.sans(700); t.color = if (dv.off) offFg else onFg
            val maxW = box.width() - dp(32f)
            var label = dv.label
            while (label.length > 4 && t.measureText(label) > maxW) label = label.dropLast(2).trimEnd() + "…"
            if (box.height() >= dp(26f)) c.drawText(label, box.left + dp(16f), box.top + minOf(box.height() / 2 + t.textSize / 3, dp(14f) + t.textSize), t)
        }
        nowH?.let { n ->
            val yy = y(n)
            p.color = handColor; p.strokeWidth = dp(3f)
            c.drawLine(dp(40f), yy, right, yy, p)
            p.style = Paint.Style.FILL
            p.color = bgColor; c.drawCircle(dp(41f), yy, dp(9f), p)
            p.color = handColor; c.drawCircle(dp(41f), yy, dp(6f), p)
            t.textSize = sp(12f); t.typeface = V2.sans(700)
            val tw = t.measureText(nowLabel)
            val r = RectF(right - tw - dp(16f), yy - dp(22f), right, yy - dp(4f))
            c.drawRoundRect(r, dp(8f), dp(8f), p)
            t.color = bgColor; c.drawText(nowLabel, r.left + dp(8f), r.bottom - dp(5f), t)
        }
    }
}
