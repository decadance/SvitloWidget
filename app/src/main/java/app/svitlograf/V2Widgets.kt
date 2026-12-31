package app.svitlograf

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** 2.0 widgets: the app's cards on the home screen. Each has one look that adapts to its size. */
open class V2Widget : Widget()
class WidgetStatus : V2Widget()
class WidgetDay : V2Widget()
class WidgetNext : V2Widget()
class WidgetPlaces : V2Widget()

object V2Widgets {
    enum class Kind { STATUS, DAY, NEXT, PLACES }

    private val kinds = mapOf(
        WidgetStatus::class.java.name to Kind.STATUS, WidgetDay::class.java.name to Kind.DAY,
        WidgetNext::class.java.name to Kind.NEXT, WidgetPlaces::class.java.name to Kind.PLACES,
    )
    private val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val dialHours4 = intArrayOf(0, 6, 12, 18)
    private val dialLabels4 = arrayOf("00", "06", "12", "18")
    private val dialHours2 = intArrayOf(0, 12)
    private val dialLabels2 = arrayOf("00", "12")

    private class DrawTools {
        val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val wave = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
        val measure = android.text.TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = Typeface.create("google-sans-text", Typeface.NORMAL)
        }
        val oval = RectF()
        val path = Path()
    }

    private val drawTools = object : ThreadLocal<DrawTools>() {
        override fun initialValue() = DrawTools()
    }

    private data class DialKey(val size: Int, val dBits: Int, val sig: String?, val nowMin: Int, val labels: Boolean, val sides: Boolean)
    private data class WaveKey(val w: Int, val h: Int, val dBits: Int, val fracQ: Int)

    private val dialCache = BitmapCache<DialKey, Array<Bitmap?>>(3 * MIB, 10) { layers ->
        layers.sumOf { it?.allocationByteCount ?: 0 }
    }
    private val waveCache = BitmapCache<WaveKey, Pair<Bitmap, Bitmap>>(MIB, 10) {
        it.first.allocationByteCount + it.second.allocationByteCount
    }

    /** Tap codes of the Places rows, apart from the widget ids the other widgets use. */
    private const val ROW_CODES = 1_000_000

    fun kindOfClass(cls: Class<*>): Kind? = kinds[cls.name]

    fun kindOf(mgr: AppWidgetManager, widgetId: Int): Kind? =
        runCatching { mgr.getAppWidgetInfo(widgetId) }.getOrNull()?.provider?.className?.let { kinds[it] }

    fun update(ctx: Context, mgr: AppWidgetManager, widgetId: Int, kind: Kind, prefs: Prefs, feed: Feed?) {
        val place = prefs.placeForWidget(widgetId)
        val now = LocalDateTime.now(KYIV)
        val options = mgr.getAppWidgetOptions(widgetId)
        val sizes = if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            options?.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
                .filter { it.width > 0 && it.height > 0 }.distinctBy { it.width.toInt() to it.height.toInt() }.take(4)
        } else emptyList()
        val views = if (Build.VERSION.SDK_INT >= 31 && sizes.isNotEmpty()) {
            RemoteViews(sizes.associateWith { build(ctx, kind, place, it.width.toInt(), it.height.toInt(), now, prefs, feed, widgetId) })
        } else {
            val w = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)?.takeIf { it > 0 } ?: 300
            val h = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)?.takeIf { it > 0 } ?: 160
            build(ctx, kind, place, w, h, now, prefs, feed, widgetId)
        }
        mgr.updateAppWidget(widgetId, views)
    }

    fun preview(ctx: Context, place: Place?, kind: Kind, now: LocalDateTime): RemoteViews {
        val prefs = Prefs(ctx)
        val (w, h) = when (kind) { Kind.DAY -> 160 to 160; else -> 320 to 170 }
        return build(ctx, kind, place, w, h, now, prefs, Store.load(ctx), 0)
    }

    fun build(ctx: Context, kind: Kind, place: Place?, w: Int, h: Int, now: LocalDateTime, prefs: Prefs, feed: Feed?, widgetId: Int, previewPlaces: List<Place>? = null): RemoteViews =
        when (kind) {
            Kind.STATUS -> status(ctx, place, w, h, now, feed, widgetId, (previewPlaces ?: prefs.places).size > 1)
            Kind.DAY -> day(ctx, place, w, h, now, feed, widgetId)
            Kind.NEXT -> next(ctx, place, w, h, now, feed, widgetId, (previewPlaces ?: prefs.places).size > 1)
            Kind.PLACES -> places(ctx, w, h, now, previewPlaces ?: prefs.places, feed, widgetId)
        }

    // --- helpers ---

    private class S(ctx: Context, val place: Place?, feed: Feed?, val now: LocalDateTime) {
        val region = feed?.region(place?.region)
        val configured = place?.configured == true
        val days = place?.group?.let { region?.days(it) }.orEmpty()
        val snap = Prefs(ctx).displaySnapshot(region, place?.group, now)
        val warning = snap.warning
        val scheduled = if (configured) snap.power else Power.UNKNOWN
        /** A fresh SvitloBot fact wins over the schedule; then there is no schedule countdown. */
        val actual = Facts.of(ctx, place, scheduled, configured, now.atZone(KYIV).toInstant().toEpochMilli())
        val state = actual.power
        val next = snap.nextChange.takeIf { configured && warning == null && snap.power != Power.UNKNOWN && !actual.offSchedule }
        val note = Facts.note(ctx, actual, snap.nextChange.takeIf { configured }, now)
        val lastKnown = Facts.lastKnownLabel(ctx, actual)
        fun <T> pick(on: T, off: T, unknown: T) = when (state) { Power.ON -> on; Power.OFF -> off; else -> unknown }
    }

    private fun color(v: RemoteViews, ctx: Context, id: Int, method: String, res: Int) {
        if (method != "setTextColor") v.setInt(id, "setColorFilter", ctx.getColor(res))
        else if (Build.VERSION.SDK_INT >= 31) v.setColorStateList(id, method, res)
        else v.setTextColor(id, ctx.getColor(res))
    }

    private fun openIntent(ctx: Context, place: Place?, code: Int): PendingIntent {
        val open = Intent(ctx, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { place?.let { putExtra(MainActivity.EXTRA_PLACE, it.id) } }
        return PendingIntent.getActivity(ctx, code, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun countdown(v: RemoteViews, id: Int, now: LocalDateTime, next: LocalDateTime?) {
        if (next == null) { v.setViewVisibility(id, View.GONE); return }
        v.setChronometer(id, SystemClock.elapsedRealtime() + kyivMillisBetween(now, next), null, true)
        v.setChronometerCountDown(id, true)
        v.setViewVisibility(id, View.VISIBLE)
    }

    /** "Off at 21:00" / "Back on tomorrow at 07:00", or why there is no countdown. */
    private fun nextLabel(ctx: Context, s: S, short: Boolean): String {
        if (s.actual.offSchedule) return if (short) Facts.short(ctx, s.actual) else s.note.orEmpty()
        val next = s.next ?: return ctx.getString(when {
            !s.configured -> R.string.setup_short
            s.snap.power == Power.UNKNOWN -> R.string.not_published
            s.snap.tomorrow == null -> if (short) R.string.v2_until_eod_short else R.string.until_eod
            else -> R.string.no_change
        })
        val midnight = next.toLocalDate() != s.now.toLocalDate() && next.hour == 0 && next.minute == 0
        val tomorrow = next.toLocalDate() != s.now.toLocalDate() && !midnight
        val time = if (midnight) "24:00" else formatHm(next.hour, next.minute)
        if (short) return ctx.getString(if (tomorrow) R.string.c_until_tomorrow else R.string.c_until, time)
        val on = s.state == Power.ON
        return ctx.getString(if (on) (if (tomorrow) R.string.next_off_at_tomorrow else R.string.next_off_at)
            else (if (tomorrow) R.string.next_on_at_tomorrow else R.string.next_on_at), time)
    }

    private fun statusText(ctx: Context, s: S) = ctx.getString(when {
        s.warning != null && s.state == Power.UNKNOWN -> R.string.unknown_state
        !s.configured -> R.string.power_setup
        s.state == Power.ON -> R.string.power_on
        s.state == Power.OFF -> R.string.power_off
        else -> R.string.power_unknown
    })

    /** Why a row has no countdown, short enough for the right edge of a row. */
    private fun shortState(ctx: Context, s: S) = s.warning?.let { ctx.getString(it.short) } ?: if (s.actual.offSchedule) Facts.short(ctx, s.actual) else ctx.getString(when {
        !s.configured -> R.string.v2_not_set_short
        s.snap.power == Power.UNKNOWN -> R.string.v2_no_schedule_short
        s.snap.tomorrow == null -> R.string.v2_until_eod_short
        else -> R.string.v2_no_change_short
    })

    private fun px(ctx: Context, dp: Float) = (dp * ctx.resources.displayMetrics.density).toInt().coerceAtLeast(8)

    // --- Status: the hero card ---

    private fun status(ctx: Context, place: Place?, w: Int, h: Int, now: LocalDateTime, feed: Feed?, widgetId: Int, multi: Boolean): RemoteViews {
        val s = S(ctx, place, feed, now)
        val v = RemoteViews(ctx.packageName, R.layout.widget_v2_status)
        val fg = s.pick(R.color.power_on_on_container, R.color.power_off_on_container, R.color.w_on_surface)
        v.setInt(android.R.id.background, "setBackgroundResource", if (Glass.enabled(ctx)) s.pick(R.drawable.glass_on, R.drawable.glass_off, R.drawable.glass_unknown)
            else s.pick(R.drawable.v2w_bg_on, R.drawable.v2w_bg_off, R.drawable.v2w_bg_unknown))
        v.setImageViewResource(R.id.badge, s.pick(R.drawable.v2_cookie_on, R.drawable.v2_cookie_off, R.drawable.v2_cookie_unknown))
        color(v, ctx, R.id.status, "setTextColor", fg)
        color(v, ctx, R.id.sub, "setTextColor", fg)
        color(v, ctx, R.id.next, "setTextColor", fg)
        color(v, ctx, R.id.countdown, "setTextColor", fg)
        color(v, ctx, R.id.fact, "setTextColor", fg)
        val fontScale = ctx.resources.configuration.fontScale
        val emergency = s.warning?.emergency == true
        v.setViewVisibility(R.id.badge, if (w - 84 >= 96 * fontScale) View.VISIBLE else View.GONE)
        val tight = s.warning != null && s.state == Power.UNKNOWN && w - 84 < 120 * fontScale
        v.setTextViewText(R.id.status, if (tight) ctx.getString(R.string.status_short_unknown) else statusText(ctx, s))
        val side = px(ctx, 16f)
        val vertical = if (h < 100) px(ctx, 8f) else side
        v.setViewPadding(android.R.id.background, side, vertical, side, vertical)
        // Off schedule: the stretch is the fact's, not the schedule's.
        val start = if (!s.configured || s.warning != null) null else if (s.actual.offSchedule) s.actual.since
            else V2.stretchStart(V2.withYesterday(ctx, s.region?.id, place?.group, s.days, now), now)
        val name = place?.displayName(ctx).takeIf { multi }
        val since = start?.let { ctx.getString(R.string.v2_since, formatHm(it.hour, it.minute), Widget.duration(ctx, kyivMillisBetween(it, now) / 60_000 * 60_000)).substringBefore(" · ") }
        v.setTextViewText(R.id.sub, listOfNotNull(name, s.lastKnown ?: since).joinToString(" · ").ifEmpty { place?.group?.let { ctx.getString(R.string.group_fmt, it) } ?: "" })
        val wrap = emergency && h >= 80 + 30 * fontScale
        v.setTextViewText(R.id.next, when {
            s.warning != null -> if (w >= 360 && !s.warning.emergency) ctx.getString(R.string.tv_updated_stale, kyivStamp(s.warning.updated)) else ctx.getString(s.warning.short)
            s.actual.offSchedule -> Facts.note(ctx, s.actual, s.snap.nextChange, now, Facts.formFor(w - 32))
            s.lastKnown != null && (h < 150 || w < 260 || fontScale > 1.15f && w < 340) -> s.lastKnown
            // The status already says "Немає графіка"; the long wording doesn't fit a narrow card.
            s.configured && s.snap.power == Power.UNKNOWN && w < 300 -> ctx.getString(R.string.v2_no_schedule_short)
            // Same for "until midnight · tomorrow unknown": a narrow card keeps "until midnight".
            s.configured && s.next == null && s.snap.tomorrow == null && w < 300 * fontScale -> nextLabel(ctx, s, short = true)
            else -> nextLabel(ctx, s, short = false)
        })
        v.fitEmergency(ctx, R.id.next, emergency, w - 32, 13, wrap)
        countdown(v, R.id.countdown, now, s.next.takeIf { h >= 110 })

        val sb = if (s.configured) Svitlobot.state(ctx, place?.channel) else null
        // Large fonts on a narrow card: the status needs the whole line.
        val roomy = fontScale <= 1.15f || w >= 340
        // The chip shares the status line: only on wide cards.
        if (sb == null || h < 150 || !roomy || w < 260) v.setViewVisibility(R.id.fact, View.GONE) else {
            val fresh = Facts.fresh(sb, now.atZone(KYIV).toInstant().toEpochMilli()) != null
            v.setTextViewText(R.id.fact, s.lastKnown ?: if (s.actual.offSchedule) Facts.short(ctx, s.actual) else ctx.getString(when {
                !fresh -> R.string.v2_fact_unknown
                sb.on == true -> R.string.v2_fact_on
                else -> R.string.v2_fact_off
            }))
            v.setViewVisibility(R.id.fact, View.VISIBLE)
        }
        // Compact heights: drop the wave, then the line under the status.
        val showWave = h >= 150 && s.next != null && start != null
        v.setViewVisibility(R.id.wave_box, if (showWave) View.VISIBLE else View.GONE)
        v.setViewVisibility(R.id.sub, if (h >= 120 && (!wrap || h >= 66 + 55 * fontScale)) View.VISIBLE else View.GONE)
        if (showWave) {
            val frac = kyivMillisBetween(start!!, now).toFloat() / kyivMillisBetween(start, s.next!!).coerceAtLeast(1)
            val (done, track) = wave(px(ctx, w - 32f), px(ctx, 12f), ctx.resources.displayMetrics.density, frac)
            v.setImageViewBitmap(R.id.wave_done, done); v.setImageViewBitmap(R.id.wave_track, track)
            color(v, ctx, R.id.wave_done, "setColorFilter", fg); color(v, ctx, R.id.wave_track, "setColorFilter", fg)
        }
        v.setOnClickPendingIntent(android.R.id.background, openIntent(ctx, place, widgetId))
        return v
    }

    private fun wave(w: Int, h: Int, d: Float, frac: Float): Pair<Bitmap, Bitmap> {
        val clamped = frac.coerceIn(0f, 1f)
        val key = WaveKey(w, h, java.lang.Float.floatToRawIntBits(d), kotlin.math.round(clamped * 1000f).toInt())
        waveCache[key]?.let { return it }

        val done = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val track = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val stroke = 4.5f * d; val amp = 3f * d; val wl = 30 * d
        val dt = drawTools.get()!!
        val p = dt.wave.apply { strokeWidth = stroke; alpha = 255 }
        val left = stroke; val right = w - stroke; val cy = h / 2f
        val end = left + (right - left) * clamped
        if (end < right - stroke * 2) {
            p.alpha = 90
            Canvas(track).drawLine(minOf(end + stroke * 2, right), cy, right, cy, p)
            p.alpha = 255
        }
        if (end > left) {
            val path = dt.path.apply { reset() }
            val k = (2.0 * PI / wl).toFloat()
            val step = 2f * d
            var x = left
            path.moveTo(x, cy)
            x += step
            while (x < end) {
                path.lineTo(x, cy + amp * sin((x - left) * k))
                x += step
            }
            path.lineTo(end, cy + amp * sin((end - left) * k))
            Canvas(done).drawPath(path, p)
        }
        return (done to track).also { waveCache[key] = it }
    }

    // --- Day: the dial ---

    private fun day(ctx: Context, place: Place?, w: Int, h: Int, now: LocalDateTime, feed: Feed?, widgetId: Int): RemoteViews {
        val s = S(ctx, place, feed, now)
        val v = RemoteViews(ctx.packageName, R.layout.widget_v2_day)
        v.setInt(android.R.id.background, "setBackgroundResource", if (Glass.enabled(ctx)) R.drawable.glass_surface else R.drawable.v2w_surface)
        val minDim = minOf(w, h)
        val density = ctx.resources.displayMetrics.density
        val size = (minDim * density).toInt().coerceAtLeast(8)
        // The text sits inside the ring: its side margins follow the dial, so small dials keep the countdown whole.
        val inset = ((minDim * 0.2f + (w - minDim) / 2f - 1f) * density).toInt().coerceAtLeast(8)
        val small = minDim < 140 && s.next != null
        v.setViewPadding(R.id.center, inset, 0, inset, if (small) (3 * density).toInt() else 0)
        if (Build.VERSION.SDK_INT >= 31) {
            // A wrap-content Chronometer reserves its largest font even after auto-sizing.
            v.setViewLayoutHeight(R.id.icon, if (small) minDim * 0.14f else 22f, TypedValue.COMPLEX_UNIT_DIP)
            v.setViewLayoutHeight(R.id.countdown, (minDim * 0.18f).coerceIn(17f, 32f), TypedValue.COMPLEX_UNIT_DIP)
        }
        val emergency = s.warning?.emergency == true
        val l = dial(size, density, s.snap.today, if (s.snap.today != null) V2.nowHours(now) else null,
            labels = minDim >= 150, sides = s.next == null && !emergency)
        fun bindLayer(id: Int, b: Bitmap?) {
            if (b != null) { v.setImageViewBitmap(id, b); v.setViewVisibility(id, View.VISIBLE) } else v.setViewVisibility(id, View.GONE)
        }
        bindLayer(R.id.d_track, l[0]); bindLayer(R.id.d_on, l[1]); bindLayer(R.id.d_off, l[2]); bindLayer(R.id.d_hand, l[3]); bindLayer(R.id.d_text, l[4])
        countdown(v, R.id.countdown, now, s.next)
        // Subtract both 6dp background paddings and allow 1dp for rounding in the host.
        val room = w - 13f - 2 * inset / density
        if (emergency) {
            v.fitEmergency(ctx, R.id.until, true, room.toInt(), 12, wrap = minDim >= 130)
            v.setViewVisibility(R.id.until, View.VISIBLE)
        } else {
            // The line below the timer has a shorter chord than the center of the dial.
            val width = if (small && s.lastKnown == null) minOf(room, minDim * 0.45f) else room
            dayLabel(ctx, v, s, width * density)
        }
        v.setImageViewResource(R.id.icon, s.pick(R.drawable.v2_cookie_on, R.drawable.v2_cookie_off, R.drawable.v2_cookie_unknown))
        v.setOnClickPendingIntent(android.R.id.background, openIntent(ctx, place, widgetId))
        return v
    }

    private fun dayLabel(ctx: Context, v: RemoteViews, s: S, roomPx: Float) {
        // Inside the dial: one line that shrinks to fit (no-break spaces keep "не за графіком" whole).
        val warning = s.warning?.let { ctx.getString(it.short) } ?: s.lastKnown
        val text = warning ?: if (s.next == null && !s.actual.offSchedule) statusText(ctx, s) else nextLabel(ctx, s, short = true)
        val until = text.replace(' ', '\u00A0')
        // Measure the same typeface and SP conversion as widget_v2_day, including nonlinear font scaling.
        val paint = drawTools.get()!!.measure
        val metrics = ctx.resources.displayMetrics
        var sp = 12f
        var fits: Boolean
        while (true) {
            paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
            fits = paint.measureText(until) <= roomPx
            if (fits || sp <= 8f) break
            sp -= 0.5f
        }
        v.setTextViewTextSize(R.id.until, TypedValue.COMPLEX_UNIT_SP, sp)
        v.setInt(R.id.until, "setMaxLines", 1)
        v.setContentDescription(R.id.until, warning)
        v.setTextViewText(R.id.until, if (!fits && warning != null) "⚠" else until)
        v.setViewVisibility(R.id.until, if (fits || warning != null) View.VISIBLE else View.GONE)
    }

    /** Layers: track, on, off, hand, hour labels. Hours are drawn only when the dial is big enough. */
    /** [sides]: 06 and 18 too; left out when the countdown runs across the middle. */
    internal fun dial(size: Int, d: Float, day: DaySlots?, nowH: Float?, labels: Boolean, sides: Boolean): Array<Bitmap?> {
        val key = DialKey(size, java.lang.Float.floatToRawIntBits(d), day?.signature, nowH?.let { (it * 60f).toInt() } ?: -1, labels, sides)
        dialCache[key]?.let { return it }

        val bmps = arrayOfNulls<Bitmap>(5)
        val canvases = arrayOfNulls<Canvas>(5)
        fun cv(i: Int): Canvas = canvases[i] ?: Canvas(Bitmap.createBitmap(size, size, Bitmap.Config.ALPHA_8).also { bmps[i] = it }).also { canvases[i] = it }

        val dt = drawTools.get()!!
        val c = size / 2f
        val stroke = size * 0.12f
        val r = c - stroke / 2 - 2 * d
        val oval = dt.oval.apply { set(c - r, c - r, c + r, c + r) }
        val p = dt.stroke.apply { strokeWidth = stroke; alpha = 255 }
        cv(0).drawOval(oval, p)
        if (day != null) {
            val offArr = day.off
            val degPerSlot = 360f / SLOTS
            var i = 0
            while (i < SLOTS) {
                val isOff = offArr[i]
                var j = i + 1
                while (j < SLOTS && offArr[j] == isOff) j++
                val idx = if (isOff) 2 else 1
                p.alpha = if (nowH != null && j * 0.5f <= nowH) 120 else 255
                cv(idx).drawArc(oval, i * degPerSlot - 90f + 0.8f, (j - i) * degPerSlot - 1.6f, false, p)
                i = j
            }
            p.alpha = 255
        }
        if (labels) {
            val t = dt.text.apply { textSize = size * 0.06f; typeface = V2.sans(600) }
            val hours = if (sides) dialHours4 else dialHours2
            val texts = if (sides) dialLabels4 else dialLabels2
            val rr = r - stroke / 2 - size * 0.055f
            val yOff = t.textSize / 3
            val c4 = cv(4)
            for (k in hours.indices) {
                val ang = hours[k] / 24.0 * 2 * PI - PI / 2
                c4.drawText(texts[k], c + (rr * cos(ang)).toFloat(), c + (rr * sin(ang)).toFloat() + yOff, t)
            }
        }
        if (nowH != null) {
            val ang = nowH / 24.0 * 2 * PI - PI / 2
            val x = c + (r * cos(ang)).toFloat(); val y = c + (r * sin(ang)).toFloat()
            val holeR = stroke * 0.75f
            canvases[0]?.drawCircle(x, y, holeR, clearPaint)
            canvases[1]?.drawCircle(x, y, holeR, clearPaint)
            canvases[2]?.drawCircle(x, y, holeR, clearPaint)
            cv(3).drawCircle(x, y, stroke * 0.5f, dt.dot)
        }
        dialCache[key] = bmps
        return bmps
    }

    // --- Next: upcoming outages ---

    private fun next(ctx: Context, place: Place?, w: Int, h: Int, now: LocalDateTime, feed: Feed?, widgetId: Int, multiple: Boolean): RemoteViews {
        val s = S(ctx, place, feed, now)
        val v = RemoteViews(ctx.packageName, R.layout.widget_v2_next)
        v.setInt(android.R.id.background, "setBackgroundResource", if (Glass.enabled(ctx)) R.drawable.glass_surface else R.drawable.v2w_surface)
        val title = ctx.getString(R.string.v2_upcoming)
        v.setTextViewText(R.id.title, when {
            s.warning != null -> ctx.getString(s.warning.short)
            s.lastKnown != null -> s.lastKnown
            multiple && place != null -> "${place.displayName(ctx)} · $title"
            else -> title
        })
        v.fitEmergency(ctx, R.id.title, s.warning?.emergency == true, w - 30, 15)
        v.removeAllViews(R.id.rows)
        val max = ((h - 48) / 60).coerceIn(1, 4)
        val offRow = s.actual.deviation == Deviation.OFF_UNPLANNED
        val ahead = Logic.intervals(listOfNotNull(s.snap.today, s.snap.tomorrow)).filter { it.end.isAfter(now) }.take(max - if (offRow) 1 else 0)
        val today = now.toLocalDate()
        // Off schedule now: say so first, the scheduled outages follow.
        if (offRow) {
            val row = RemoteViews(ctx.packageName, R.layout.widget_v2_next_row)
            row.setTextViewText(R.id.time, ctx.getString(R.string.power_off))
            row.setTextViewText(R.id.sub, listOfNotNull(ctx.getString(R.string.dev_short), s.actual.since?.takeIf { w >= 280 }?.let { ctx.getString(R.string.dev_since_short, formatHm(it.hour, it.minute)) }).joinToString(" · "))
            row.setTextViewText(R.id.len, "")
            v.addView(R.id.rows, row)
        }
        if (ahead.isEmpty() && !offRow) {
            val row = RemoteViews(ctx.packageName, R.layout.widget_v2_next_row)
            // No schedule for today is not "no more outages today".
            row.setTextViewText(R.id.time, ctx.getString(when {
                !s.configured -> R.string.setup_short
                s.snap.today == null -> if (w < 300) R.string.v2_no_schedule_short else R.string.not_published
                s.warning != null -> R.string.warn_schedule
                // Narrow: the long wording takes two lines and is cut at the bottom of a 210 dp card.
                w < 300 -> R.string.v2_no_more_short
                else -> R.string.no_more_today
            }))
            if (w < 300) row.setTextViewTextSize(R.id.time, android.util.TypedValue.COMPLEX_UNIT_SP, 13f)
            row.setViewVisibility(R.id.sub, View.GONE); row.setTextViewText(R.id.len, "")
            v.addView(R.id.rows, row)
        }
        ahead.forEach { iv ->
            val dday = iv.start.toLocalDate()
            val overnight = iv.end.toLocalDate() != dday && !(iv.end.hour == 0 && iv.end.minute == 0)
            val row = RemoteViews(ctx.packageName, R.layout.widget_v2_next_row)
            // An outage into a day with no schedule yet has no known end (1.7.4).
            row.setTextViewText(R.id.time, if (iv.open) ctx.getString(R.string.span_open, Logic.hm(iv.start, dday)) else "${Logic.hm(iv.start, dday)} – ${Logic.hm(iv.end, dday)}")
            val sub = ctx.getString(when {
                s.warning == null && !iv.start.isAfter(now) -> if (s.actual.deviation == Deviation.ON_UNPLANNED) R.string.dev_short else R.string.now_label
                overnight && dday == today -> R.string.v2_overnight
                dday == today -> R.string.today
                else -> R.string.tomorrow
            })
            val len = if (iv.open) "" else Widget.duration(ctx, kyivMillisBetween(iv.start, iv.end))
            // Narrow widgets: the length moves under the time, so the time is never cut.
            val narrow = w < 280
            // Off schedule, the current outage row says so instead of its length on narrow widgets.
            row.setTextViewText(R.id.sub, if (narrow && len.isNotEmpty() && sub != ctx.getString(R.string.dev_short)) "$sub · $len" else sub)
            row.setTextViewText(R.id.len, if (narrow) "" else len)
            v.addView(R.id.rows, row)
        }
        v.setOnClickPendingIntent(android.R.id.background, openIntent(ctx, place, widgetId))
        return v
    }

    // --- Places: every address ---

    /**
     * Every address, sized to fit: full rows if they all fit, else dense one-line rows, else dense rows in two columns
     * (on a wide widget). Only if even that is too tall are the last addresses left out.
     */
    private fun places(ctx: Context, w: Int, h: Int, now: LocalDateTime, all: List<Place>, feed: Feed?, widgetId: Int): RemoteViews {
        val v = RemoteViews(ctx.packageName, R.layout.widget_v2_places)
        v.setInt(android.R.id.background, "setBackgroundResource", if (Glass.enabled(ctx)) R.drawable.glass_surface else R.drawable.v2w_surface)
        v.removeAllViews(R.id.rows)
        val avail = h - 16
        val full = 62; val dense = 44
        val n = all.size.coerceAtLeast(1)
        val mode = when {
            n * full <= avail + 6 -> 0
            n * dense <= avail + 4 || w < 250 -> 1
            else -> 2
        }
        fun row(i: Int, p: Place): RemoteViews {
            val s = S(ctx, p, feed, now)
            val row = RemoteViews(ctx.packageName, if (mode == 0) R.layout.widget_v2_place_row else R.layout.widget_v2_place_row_compact)
            val fg = s.pick(R.color.power_on_on_container, R.color.power_off_on_container, R.color.w_on_surface)
            row.setInt(R.id.row, "setBackgroundResource", if (Glass.enabled(ctx)) s.pick(R.drawable.glass_pill_on, R.drawable.glass_pill_off, R.drawable.glass_pill_unknown)
                else s.pick(R.drawable.v2w_row_on, R.drawable.v2w_row_off, R.drawable.v2w_row_unknown))
            row.setImageViewResource(R.id.badge, s.pick(R.drawable.v2_cookie_on, R.drawable.v2_cookie_off, R.drawable.v2_cookie_unknown))
            row.setTextViewText(R.id.name, p.displayName(ctx))
            countdown(row, R.id.countdown, now, s.next)
            if (mode == 0) {
                listOf(R.id.name, R.id.where, R.id.countdown, R.id.until).forEach { color(row, ctx, it, "setTextColor", fg) }
                row.setTextViewText(R.id.where, if (s.configured) statusText(ctx, s) + (p.group?.let { " · " + ctx.getString(R.string.group_lower, it) } ?: "") else ctx.getString(R.string.place_not_set))
                // "Not configured" is already shown on the right. Keep the whole
                // address column for the name if the longer explanation won't fit.
                val narrow = w < 260 * ctx.resources.configuration.fontScale
                row.setViewVisibility(R.id.badge, if (narrow && s.lastKnown != null) View.GONE else View.VISIBLE)
                row.setViewVisibility(R.id.where, if (!s.configured && narrow) View.GONE else View.VISIBLE)
                // Give the warning its own measured column instead of clipping it
                // beside the address. Keep the schedule countdown in the row above.
                row.setTextViewText(R.id.until, s.lastKnown ?: if (s.next != null) nextLabel(ctx, s, short = true) else shortState(ctx, s))
                row.setContentDescription(R.id.until, s.lastKnown)
            } else {
                listOf(R.id.name, R.id.countdown, R.id.until).forEach { color(row, ctx, it, "setTextColor", fg) }
                // Dense rows: the countdown, or why there is none.
                row.setTextViewText(R.id.until, s.lastKnown ?: shortState(ctx, s))
                row.setViewVisibility(R.id.until, if (s.next == null || s.lastKnown != null) View.VISIBLE else View.GONE)
                if (s.lastKnown != null) row.setViewVisibility(R.id.countdown, View.GONE)
            }
            if (s.warning?.emergency == true) {
                val rowWidth = if (mode == 2) (w - 20) / 2 else w - 16
                val room = minOf(120, rowWidth - if (mode == 0) 120 else 104)
                row.fitEmergency(ctx, R.id.until, true, room, if (mode == 0) 11 else 12, wrap = true)
            }
            row.setOnClickPendingIntent(R.id.row, openIntent(ctx, p, ROW_CODES + widgetId * 10 + i))
            return row
        }
        if (mode == 2) {
            val pairs = (avail + 4) / dense
            all.take(pairs * 2).withIndex().chunked(2).forEach { pair ->
                val line = RemoteViews(ctx.packageName, R.layout.widget_v2_place_pair)
                pair.forEachIndexed { k, (i, p) -> line.addView(if (k == 0) R.id.left else R.id.right, row(i, p)) }
                v.addView(R.id.rows, line)
            }
        } else {
            val fit = ((avail + if (mode == 0) 6 else 4) / (if (mode == 0) full else dense)).coerceAtLeast(1)
            all.take(fit).forEachIndexed { i, p -> v.addView(R.id.rows, row(i, p)) }
        }
        v.setOnClickPendingIntent(android.R.id.background, openIntent(ctx, null, widgetId))
        return v
    }
}
