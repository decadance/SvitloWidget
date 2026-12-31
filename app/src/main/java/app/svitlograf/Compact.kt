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
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import java.time.LocalDateTime

/** A layout per widget size, picked by the user per size (in the app, or per widget). Null means "use the classic widget". */
object Compact {
    /** [layouts] are this file's; an index past them means the classic widget ([Widget]'s own layouts). */
    enum class Bucket(val key: String, val label: String, val names: Int, val layouts: List<Int>, val default: Int, val previewW: Int, val previewH: Int) {
        S11("11", "1×1", R.array.looks_11, listOf(R.layout.widget_c11a, R.layout.widget_c11b, R.layout.widget_c11c), 0, 100, 100),
        S21("21", "2×1", R.array.looks_21, listOf(R.layout.widget_c21a, R.layout.widget_c21b, R.layout.widget_c21c), 0, 210, 100),
        S12("12", "1×2", R.array.looks_12, listOf(R.layout.widget_c12a, R.layout.widget_c12b), 1, 100, 210),
        S22("22", "2×2", R.array.looks_22, listOf(R.layout.widget_c22a, R.layout.widget_c22b, R.layout.widget_c22c), 1, 210, 210),
        S41("41", "4×1", R.array.looks_41, listOf(R.layout.widget_c41a, R.layout.widget_c41b), 2, 330, 100),
        S42("42", "4×2", R.array.looks_42, listOf(R.layout.widget_c42a, R.layout.widget_c42b), 2, 330, 210),
        /** Classic widget only: 0 = big countdown, 1 = countdown pill. */
        S43("43", "4×3+", R.array.looks_43, emptyList(), 1, 330, 320);

        /** How many looks this size offers (the names in [names]): its layouts, plus the classic widget where it fits. */
        val count get() = when (this) { S43 -> 2; S41, S42 -> layouts.size + 1; else -> layouts.size }
    }

    fun bucket(w: Int, h: Int): Bucket? {
        val cols = when { w < 150 -> 1; w < 280 -> 2; else -> 4 }
        val rows = when { h < 150 -> 1; h < 270 -> 2; else -> 3 }
        return when {
            cols == 1 && rows == 1 -> Bucket.S11
            cols == 1 -> Bucket.S12
            cols == 2 && rows == 1 -> Bucket.S21
            cols == 2 -> Bucket.S22
            rows == 1 -> Bucket.S41
            rows == 2 -> Bucket.S42
            else -> Bucket.S43
        }
    }

    fun build(
        context: Context, place: Place?, options: Bundle?, now: LocalDateTime, region: RegionData?,
        elapsedNow: Long, clickCode: Int, prefs: Prefs, style: (Bucket) -> Int = { prefs.widgetVariant(it) },
    ): RemoteViews? {
        if (Build.VERSION.SDK_INT < 31 || options == null) return null
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
        if (w <= 0 || h <= 0) return null
        val b = bucket(w, h) ?: return null
        val layout = b.layouts.getOrNull(style(b)) ?: return null

        val ctx = context.localized()
        val d = ctx.resources.displayMetrics.density
        val v = RemoteViews(ctx.packageName, layout)
        val glass = Glass.enabled(ctx)
        val group = place?.group
        val configured = place?.configured == true
        val snap = prefs.displaySnapshot(region, group, now)
        // A fresh SvitloBot fact wins over the schedule (then there is no schedule countdown).
        val actual = Facts.of(ctx, place, if (configured) snap.power else Power.UNKNOWN, configured, now.atZone(KYIV).toInstant().toEpochMilli())
        val state = actual.power
        val lastKnown = Facts.lastKnownLabel(ctx, actual)
        fun pick(on: Int, off: Int, unknown: Int) = when (state) { Power.ON -> on; Power.OFF -> off; else -> unknown }

        if (layout == R.layout.widget_c21a) v.setViewVisibility(R.id.until, View.VISIBLE)
        // Texts. Every visible text is set here: layout XML text would be resolved in the system language, not the app's.
        if (layout == R.layout.widget_c22c) {
            v.setTextViewText(R.id.t_today, ctx.getString(R.string.today))
            v.setTextViewText(R.id.t_tomorrow, ctx.getString(R.string.tomorrow))
        }
        val setup = place?.region == null || group == null
        val unknown = if (snap.warning != null) R.string.status_short_unknown else R.string.power_unknown
        v.setTextViewText(R.id.status, ctx.getString(if (setup) R.string.compact_no_address else pick(R.string.power_on, R.string.power_off, unknown)))
        val next = snap.nextChange.takeIf { configured && snap.power != Power.UNKNOWN && !actual.offSchedule }
        val emergency = snap.warning?.emergency == true
        if (snap.warning != null) {
            if (!emergency) {
                val warning = if (w < 220 || layout == R.layout.widget_c21b) "⚠" else ctx.getString(snap.warning.short)
                v.setTextViewText(R.id.label, warning)
                v.setTextViewText(R.id.verb2, warning)
                v.setTextViewText(R.id.until, warning)
            }
            v.setTextViewText(R.id.verb, "")
            v.setTextViewText(R.id.at, "⚠")
            v.setViewVisibility(R.id.countdown, View.GONE)
        } else if (actual.offSchedule) {
            // Off schedule: the long note where a line is wide enough, "не за графіком" in the small looks.
            val short = Facts.note(ctx, actual, snap.nextChange, now, short = true).orEmpty()
            // The 4×2 ring leaves only the column beside it.
            val labelW = if (layout == R.layout.widget_c42b) w - h - 30 else w - 100
            v.setTextViewText(R.id.label, Facts.note(ctx, actual, snap.nextChange, now, Facts.formFor(labelW)).orEmpty())
            v.setTextViewText(R.id.verb2, short)
            v.setTextViewText(R.id.until, short)
            v.setTextViewText(R.id.verb, "")
            v.setTextViewText(R.id.at, "—")
            v.setViewVisibility(R.id.countdown, View.GONE)
        } else if (next != null) {
            val midnight = next.toLocalDate() != now.toLocalDate() && next.hour == 0 && next.minute == 0
            val tomorrow = next.toLocalDate() != now.toLocalDate() && !midnight
            val time = if (midnight) "24:00" else formatHm(next.hour, next.minute)
            val on = snap.power == Power.ON
            fun s(onToday: Int, onTomorrow: Int, offToday: Int, offTomorrow: Int) =
                ctx.getString(if (on) (if (tomorrow) onTomorrow else onToday) else (if (tomorrow) offTomorrow else offToday), time)
            // The 4×2 ring leaves a narrow column: "до 10:30" under the status instead of "Увімкнуть о 10:30".
            val narrowColumn = layout == R.layout.widget_c42b && w - h < 200
            v.setTextViewText(R.id.label, when {
                layout == R.layout.widget_c41b -> s(R.string.next_off, R.string.next_off_tomorrow, R.string.next_on, R.string.next_on_tomorrow)
                narrowColumn -> ctx.getString(if (tomorrow) R.string.c_until_tomorrow else R.string.c_until, time)
                else -> s(R.string.next_off_at, R.string.next_off_at_tomorrow, R.string.next_on_at, R.string.next_on_at_tomorrow)
            })
            // 1×1 "Time": a small "until" over the big time.
            v.setTextViewText(R.id.verb, ctx.getString(if (tomorrow) R.string.c_until_word_tomorrow else R.string.c_until_word))
            v.setTextViewText(R.id.verb2, ctx.getString(if (on) R.string.c_off_two else R.string.c_on_two, time))
            v.setTextViewText(R.id.until, ctx.getString(if (tomorrow) R.string.c_until_tomorrow else R.string.c_until, time))
            v.setTextViewText(R.id.at, time)
            v.setChronometer(R.id.countdown, elapsedNow + kyivMillisBetween(now, next), null, true)
            v.setChronometerCountDown(R.id.countdown, true)
            v.setViewVisibility(R.id.countdown, View.VISIBLE)
        } else {
            val singleLabel = layout == R.layout.widget_c21b || layout == R.layout.widget_c21c ||
                layout == R.layout.widget_c22a || b == Bucket.S12
            val idle = when {
                setup -> if (singleLabel) ctx.getString(R.string.compact_no_address) else ""
                snap.power == Power.UNKNOWN -> if (singleLabel || state != Power.UNKNOWN) ctx.getString(R.string.power_unknown) else ""
                snap.tomorrow == null -> ctx.getString(R.string.v2_until_eod_short)
                else -> ctx.getString(R.string.no_change)
            }
            if (layout == R.layout.widget_c21a && idle.isEmpty()) v.setViewVisibility(R.id.until, View.GONE)
            v.setTextViewText(R.id.label, idle)
            v.setTextViewText(R.id.verb2, idle)
            v.setTextViewText(R.id.until, idle)
            v.setTextViewText(R.id.verb, "")
            v.setTextViewText(R.id.at, "—")
            v.setViewVisibility(R.id.countdown, View.GONE)
        }
        if (lastKnown != null && snap.warning == null && !actual.offSchedule) {
            val label = if (w < 220) ctx.getString(if (actual.lastKnown == true) R.string.fact_last_on_short else R.string.fact_last_off_short) else lastKnown
            v.setTextViewText(R.id.label, label)
            v.setTextViewText(R.id.verb2, label)
            v.setTextViewText(R.id.until, label)
            v.setViewVisibility(R.id.until, View.VISIBLE)
        }
        // Width left for the warning after padding, icons and adjacent text.
        when (layout) {
            R.layout.widget_c12a, R.layout.widget_c12b ->
                v.fitEmergency(ctx, R.id.until, emergency, w - if (layout == R.layout.widget_c12a) 27 else 16, 12, wrap = true)
            R.layout.widget_c21a -> v.fitEmergency(ctx, R.id.until, emergency, w - 82, if (actual.offSchedule && w < 200) 11 else 13, emergency && h >= 85)
            R.layout.widget_c21b -> v.fitEmergency(ctx, R.id.verb2, emergency, w - 32, 12, wrap = true)
            R.layout.widget_c21c -> v.fitEmergency(ctx, R.id.until, emergency, w - 76, 13, emergency)
            R.layout.widget_c22a -> v.fitEmergency(ctx, R.id.until, emergency, minOf(w, h) - 48, 12, emergency)
            R.layout.widget_c22b -> v.fitEmergency(ctx, R.id.label, emergency, w - 32, 13, emergency)
            R.layout.widget_c22c -> v.fitEmergency(ctx, R.id.until, emergency, w - 28, 13)
            R.layout.widget_c41a -> v.fitEmergency(ctx, R.id.until, emergency, w - 78 - (120 * ctx.resources.configuration.fontScale).toInt(), 12, emergency && h >= 85)
            R.layout.widget_c41b -> v.fitEmergency(ctx, R.id.label, emergency, w - 16, 15)
            R.layout.widget_c42a -> v.fitEmergency(ctx, R.id.label, emergency, w - 32, 13)
            R.layout.widget_c42b -> {
                v.fitEmergency(ctx, R.id.label, emergency, w - h - 14, 13, emergency)
                v.setInt(R.id.intervals, "setMaxLines", if (snap.warning != null && h >= 180) 3 else 2)
            }
        }
        // Narrow 2×1 pill: "до 10:30" and the countdown don't both fit; the countdown stays.
        if (layout == R.layout.widget_c21a && next != null && !actual.offSchedule && lastKnown == null && w < 200) v.setViewVisibility(R.id.until, View.GONE)
        // With a stale source, keep both the explicit last-known warning and
        // the schedule timer. The status text already identifies current power.
        if (layout == R.layout.widget_c21a) v.setViewVisibility(R.id.badge,
            if (lastKnown != null && snap.warning == null && next != null && w < 220 * ctx.resources.configuration.fontScale) View.GONE else View.VISIBLE)
        val fetched = prefs.fetchedAt(region?.id, group)
        val title = if (group != null) ctx.getString(R.string.group_fmt, group) else ctx.getString(R.string.app_name)
        val stale = prefs.isStale(region?.id, group)
        v.setTextViewText(R.id.subtitle, if (fetched == 0L) title else
            ctx.getString(if (stale) R.string.updated_stale_fmt else R.string.updated_fmt, title, kyivStamp(fetched)))
        v.setTextViewText(R.id.intervals, snap.today?.let { ctx.getString(R.string.intervals_today, snap.widgetIntervals(ctx, it)) }.orEmpty())

        // State colours and shapes; colour resources resolve in the launcher, so dark theme and Material You follow.
        val onContainer = pick(R.color.power_on_on_container, R.color.power_off_on_container, R.color.w_on_surface_variant)
        v.setImageViewResource(R.id.badge, pick(R.drawable.badge_on, R.drawable.badge_off, R.drawable.badge_unknown))
        v.setImageViewResource(R.id.shape_bg, pick(R.drawable.c_shape_on, R.drawable.c_shape_off, R.drawable.c_shape_unknown))
        val icon = when (layout) {
            R.layout.widget_c11b, R.layout.widget_c12a, R.layout.widget_c22a -> pick(R.drawable.c_ic_on_c, R.drawable.c_ic_off_c, R.drawable.c_ic_unknown_c)
            R.layout.widget_c21c -> pick(R.drawable.c_ic_on_inv, R.drawable.c_ic_off_inv, R.drawable.c_ic_unknown_inv)
            R.layout.widget_c41b -> pick(R.drawable.c_ic_on_glance, R.drawable.c_ic_off_glance, R.drawable.c_ic_unknown_glance)
            else -> pick(R.drawable.c_ic_on_oc, R.drawable.c_ic_off_oc, R.drawable.c_ic_unknown_oc)
        }
        v.setContentDescription(android.R.id.background, snap.warning?.let { ctx.getString(it.short) } ?: lastKnown)
        if ((snap.warning != null || lastKnown != null) && (layout == R.layout.widget_c11a || layout == R.layout.widget_c11b)) {
            v.setImageViewResource(R.id.icon, android.R.drawable.ic_dialog_alert)
        } else v.setImageViewResource(R.id.icon, icon)
        when (layout) {
            R.layout.widget_c11b, R.layout.widget_c22a ->
                v.setImageViewResource(R.id.circle_bg, if (glass) R.drawable.glass_circle else R.drawable.c_circle)
            R.layout.widget_c41b ->
                v.setInt(android.R.id.background, "setBackgroundResource", if (glass) R.drawable.glass_transparent else 0)
            R.layout.widget_c11a -> v.setColorStateList(R.id.countdown, "setTextColor", onContainer)
            R.layout.widget_c11c -> {
                v.setInt(android.R.id.background, "setBackgroundResource", if (glass) pick(R.drawable.glass_on, R.drawable.glass_off, R.drawable.glass_unknown) else pick(R.drawable.c_tile_on, R.drawable.c_tile_off, R.drawable.c_tile_unknown))
                v.setColorStateList(R.id.verb, "setTextColor", onContainer)
                v.setColorStateList(R.id.at, "setTextColor", onContainer)
            }
            R.layout.widget_c21c -> {
                v.setInt(android.R.id.background, "setBackgroundResource", if (glass) pick(R.drawable.glass_pill_on, R.drawable.glass_pill_off, R.drawable.glass_pill_unknown) else pick(R.drawable.c_pill_on, R.drawable.c_pill_off, R.drawable.c_pill_unknown))
                v.setInt(R.id.dot, "setBackgroundResource", pick(R.drawable.c_dot_on, R.drawable.c_dot_off, R.drawable.c_dot_unknown))
                v.setColorStateList(R.id.until, "setTextColor", onContainer)
                v.setColorStateList(R.id.countdown, "setTextColor", onContainer)
            }
            R.layout.widget_c22c -> {
                v.setInt(android.R.id.background, "setBackgroundResource", if (glass) R.drawable.glass_surface else R.drawable.widget_bg)
                v.setInt(R.id.chip, "setBackgroundResource", if (glass) pick(R.drawable.glass_pill_on, R.drawable.glass_pill_off, R.drawable.glass_pill_unknown) else pick(R.drawable.c_pill_on, R.drawable.c_pill_off, R.drawable.c_pill_unknown))
                v.setColorStateList(R.id.status, "setTextColor", onContainer)
            }
            else -> v.setInt(android.R.id.background, "setBackgroundResource", if (glass) R.drawable.glass_surface else R.drawable.widget_bg)
        }
        if (layout == R.layout.widget_c11a) v.setInt(R.id.shape_bg, "setImageAlpha", if (glass) 210 else 255)

        // Drawn parts: masks tinted by the layout, like the classic timeline.
        val nowH = if (snap.today != null) now.hour + now.minute / 60f + now.second / 3600f else null
        fun px(dp: Float) = (dp * d).toInt().coerceAtLeast(8)
        when (layout) {
            R.layout.widget_c11b -> set(v, "m", Masks.progress(px(minOf(w, h).toFloat()), d, progress(snap, now, region?.takeIf { group != null }?.days(group!!)), state == Power.OFF))
            R.layout.widget_c21b, R.layout.widget_c41a -> set(v, "m", Masks.bar(px(w - 32f), px(14f), d, snap.today, nowH, false))
            R.layout.widget_c22b, R.layout.widget_c42a -> set(v, "m", Masks.bar(px(w - 32f), px(16f), d, snap.today, nowH, false))
            R.layout.widget_c22c -> {
                set(v, "m", Masks.bar(px(w - 28f), px(20f), d, snap.today, nowH, false))
                set(v, "n", Masks.bar(px(w - 28f), px(20f), d, snap.tomorrow, null, false))
            }
            R.layout.widget_c12a -> set(v, "m", Masks.bar(px(12f), px(h - 28f), d, snap.today, nowH, true))
            R.layout.widget_c22a -> set(v, "m", Masks.ring(px(minOf(w, h).toFloat()), d, snap.today, nowH))
            R.layout.widget_c42b -> set(v, "m", Masks.ring(px(h - 24f), d, snap.today, nowH))
        }

        val open = Intent(ctx, HomeActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { place?.let { putExtra(MainActivity.EXTRA_PLACE, it.id) } }
        v.setOnClickPendingIntent(android.R.id.background,
            PendingIntent.getActivity(ctx, clickCode, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        v.setOnClickPendingIntent(R.id.refresh,
            PendingIntent.getBroadcast(ctx, 1, Intent(ctx, Widget::class.java).setAction(Widget.ACTION_REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        return v
    }

    /** Share of the current on/off stretch already gone, for the 1×1 ring. */
    private fun progress(snap: Snapshot, now: LocalDateTime, days: List<DaySlots>?): Float {
        val day = snap.today ?: return 0f
        val next = snap.nextChange ?: return 0f
        val idx = Logic.slotIndex(now)
        var i = idx
        while (i > 0 && day.off[i - 1] == day.off[idx]) i--
        var start = Logic.slotStart(day.date, i)
        if (i == 0) {
            // The stretch began before midnight: continue it into yesterday, if we have yesterday.
            val prev = days?.firstOrNull { it.date == day.date.minusDays(1) }
            if (prev == null) {
                // No yesterday: show the time left to the switch, over 12 h (a full ring for 12 h or more).
                return (kyivMillisBetween(now, next) / (12 * 3600_000f)).coerceIn(0f, 1f)
            }
            var j = prev.off.size
            while (j > 0 && prev.off[j - 1] == day.off[idx]) j--
            start = Logic.slotStart(prev.date, j)
        }
        val total = kyivMillisBetween(start, next).toFloat()
        return if (total <= 0) 0f else (kyivMillisBetween(start, now) / total).coerceIn(0f, 1f)
    }

    private fun set(v: RemoteViews, prefix: String, l: Masks.Layers) {
        fun bind(id: Int, bmp: Bitmap?) {
            if (bmp != null) { v.setImageViewBitmap(id, bmp); v.setViewVisibility(id, View.VISIBLE) }
            else v.setViewVisibility(id, View.GONE)
        }
        if (prefix == "m") {
            bind(R.id.m_track, l.track); bind(R.id.m_on, l.on); bind(R.id.m_off, l.off); bind(R.id.m_marker, l.marker)
        } else {
            bind(R.id.n_track, l.track); bind(R.id.n_on, l.on); bind(R.id.n_off, l.off); bind(R.id.n_marker, l.marker)
        }
    }
}

/** ALPHA_8 masks for bars and rings; the layout tints each layer. */
object Masks {
    class Layers(val track: Bitmap?, val on: Bitmap?, val off: Bitmap?, val marker: Bitmap?)

    private const val PAST_ALPHA = 100

    private class Layer(private val w: Int, private val h: Int) {
        var bitmap: Bitmap? = null
        private var c: Canvas? = null
        fun canvas(): Canvas {
            c?.let { return it }
            val b = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
            bitmap = b
            return Canvas(b).also { c = it }
        }
        fun canvasIfCreated(): Canvas? = c
    }

    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    private class Paints {
        val full = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = 255 }
        val past = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = PAST_ALPHA }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; alpha = 255 }
        val pastLine = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; alpha = PAST_ALPHA }
        val rect = RectF()
        val oval = RectF()
        val wedge = Path()
    }

    private val localPaints = object : ThreadLocal<Paints>() {
        override fun initialValue() = Paints()
    }

    private data class MaskKey(val kind: Int, val w: Int, val h: Int, val dBits: Int, val sig: String?, val arg: Int, val flag: Boolean)

    private val cache = BitmapCache<MaskKey, Layers>(4 * MIB, 20) {
        (it.track?.allocationByteCount ?: 0) + (it.on?.allocationByteCount ?: 0) +
            (it.off?.allocationByteCount ?: 0) + (it.marker?.allocationByteCount ?: 0)
    }

    fun bar(wPx: Int, hPx: Int, d: Float, day: DaySlots?, nowH: Float?, vertical: Boolean): Layers {
        val key = MaskKey(0, wPx, hPx, java.lang.Float.floatToRawIntBits(d), day?.signature, nowH?.let { (it * 60f).toInt() } ?: -1, vertical)
        cache[key]?.let { return it }

        val lTrack = Layer(wPx, hPx); val lOn = Layer(wPx, hPx); val lOff = Layer(wPx, hPx); val lMarker = Layer(wPx, hPx)
        val len = (if (vertical) hPx else wPx).toFloat()
        val cross = (if (vertical) wPx else hPx).toFloat()
        val thick = (cross - 6 * d).coerceAtLeast(4 * d)
        val c0 = (cross - thick) / 2
        val rad = thick / 2
        val halfGap = d
        val ps = localPaints.get()!!
        val rect = ps.rect
        val fullPaint = ps.full
        fun setRect(a: Float, b: Float) {
            if (vertical) rect.set(c0, a, c0 + thick, b) else rect.set(a, c0, b, c0 + thick)
        }
        if (day == null) {
            setRect(0f, len)
            lTrack.canvas().drawRoundRect(rect, rad, rad, fullPaint)
            return Layers(lTrack.bitmap, null, null, null).also { cache[key] = it }
        }
        val pastPaint = ps.past
        val nowPos = nowH?.let { it / 24f * len }
        val offArr = day.off
        val slotStep = len / SLOTS
        var i = 0
        while (i < SLOTS) {
            val isOff = offArr[i]
            var j = i + 1
            while (j < SLOTS && offArr[j] == isOff) j++
            val a0 = i * slotStep + if (i > 0) halfGap else 0f
            val b0 = j * slotStep - if (j < SLOTS) halfGap else 0f
            setRect(a0, b0)
            val c = if (isOff) lOff.canvas() else lOn.canvas()
            if (nowPos == null) {
                c.drawRoundRect(rect, rad, rad, fullPaint)
            } else if (b0 <= nowPos) {
                if (b0 - a0 >= thick) c.drawRoundRect(rect, rad, rad, pastPaint)
            } else if (a0 >= nowPos) {
                if (b0 - a0 >= thick) c.drawRoundRect(rect, rad, rad, fullPaint)
            } else {
                // Skip a past or future part shorter than the bar is thick: it would be a stub next to the marker.
                val past = nowPos - a0
                if (past >= thick) {
                    c.save()
                    if (vertical) c.clipRect(0f, 0f, cross, nowPos) else c.clipRect(0f, 0f, nowPos, cross)
                    c.drawRoundRect(rect, rad, rad, pastPaint)
                    c.restore()
                }
                if (b0 - nowPos >= thick) {
                    c.save()
                    if (vertical) c.clipRect(0f, nowPos, cross, len) else c.clipRect(nowPos, 0f, len, cross)
                    c.drawRoundRect(rect, rad, rad, fullPaint)
                    c.restore()
                }
            }
            i = j
        }
        if (nowPos != null) {
            val mw = 3 * d
            val holeHalf = mw / 2 + 2 * d
            if (vertical) rect.set(0f, nowPos - holeHalf, cross, nowPos + holeHalf)
            else rect.set(nowPos - holeHalf, 0f, nowPos + holeHalf, cross)
            lOn.canvasIfCreated()?.drawRect(rect, clear)
            lOff.canvasIfCreated()?.drawRect(rect, clear)
            if (vertical) rect.set(0f, nowPos - mw / 2, cross, nowPos + mw / 2)
            else rect.set(nowPos - mw / 2, 0f, nowPos + mw / 2, cross)
            lMarker.canvas().drawRoundRect(rect, mw / 2, mw / 2, fullPaint)
        }
        return Layers(lTrack.bitmap, lOn.bitmap, lOff.bitmap, lMarker.bitmap).also { cache[key] = it }
    }

    fun ring(sizePx: Int, d: Float, day: DaySlots?, nowH: Float?): Layers {
        val key = MaskKey(1, sizePx, sizePx, java.lang.Float.floatToRawIntBits(d), day?.signature, nowH?.let { (it * 60f).toInt() } ?: -1, false)
        cache[key]?.let { return it }

        val lTrack = Layer(sizePx, sizePx); val lOn = Layer(sizePx, sizePx); val lOff = Layer(sizePx, sizePx); val lMarker = Layer(sizePx, sizePx)
        val stroke = sizePx * 0.075f
        val r = sizePx / 2f - stroke * 1.1f
        val c = sizePx / 2f
        val ps = localPaints.get()!!
        val oval = ps.oval.apply { set(c - r, c - r, c + r, c + r) }
        val line = ps.line.apply { strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        if (day == null) {
            line.strokeCap = Paint.Cap.BUTT
            lTrack.canvas().drawOval(oval, line)
            return Layers(lTrack.bitmap, null, null, null).also { cache[key] = it }
        }
        val pastLine = ps.pastLine.apply { strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        val capDeg = Math.toDegrees(((stroke / 2 + d) / r).toDouble()).toFloat()
        // A past or future part shorter than this would show as a stub next to the "now" dot.
        val minDeg = Math.toDegrees((1.5f * stroke / r).toDouble()).toFloat()
        val nowDeg = nowH?.let { it / 24f * 360f - 90f }
        var wedgeBuilt = false
        val wedge = ps.wedge
        val offArr = day.off
        val degPerSlot = 360f / SLOTS
        var i = 0
        while (i < SLOTS) {
            val isOff = offArr[i]
            var j = i + 1
            while (j < SLOTS && offArr[j] == isOff) j++
            val start = i * degPerSlot - 90f + capDeg
            val sweep = (j - i) * degPerSlot - 2 * capDeg
            if (sweep > 0f) {
                val cv = if (isOff) lOff.canvas() else lOn.canvas()
                if (nowDeg == null) {
                    cv.drawArc(oval, start, sweep, false, line)
                } else if (j * degPerSlot - 90f <= nowDeg) {
                    if (sweep >= minDeg) cv.drawArc(oval, start, sweep, false, pastLine)
                } else if (i * degPerSlot - 90f >= nowDeg) {
                    if (sweep >= minDeg) cv.drawArc(oval, start, sweep, false, line)
                } else {
                    if (!wedgeBuilt) {
                        wedge.reset()
                        wedge.moveTo(c, c)
                        ps.rect.set(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
                        wedge.arcTo(ps.rect, -90f, nowDeg + 90f)
                        wedge.close()
                        wedgeBuilt = true
                    }
                    val past = (nowDeg - start).coerceIn(0f, sweep)
                    if (past >= minDeg) { cv.save(); cv.clipPath(wedge); cv.drawArc(oval, start, sweep, false, pastLine); cv.restore() }
                    if (sweep - past >= minDeg) { cv.save(); cv.clipOutPath(wedge); cv.drawArc(oval, start, sweep, false, line); cv.restore() }
                }
            }
            i = j
        }
        if (nowDeg != null) {
            val rad = Math.toRadians(nowDeg.toDouble())
            val x = c + r * Math.cos(rad).toFloat(); val y = c + r * Math.sin(rad).toFloat()
            val holeR = stroke * 1.05f
            lOn.canvasIfCreated()?.drawCircle(x, y, holeR, clear)
            lOff.canvasIfCreated()?.drawCircle(x, y, holeR, clear)
            lMarker.canvas().drawCircle(x, y, stroke * 0.7f, ps.full)
        }
        return Layers(lTrack.bitmap, lOn.bitmap, lOff.bitmap, lMarker.bitmap).also { cache[key] = it }
    }

    fun progress(sizePx: Int, d: Float, frac: Float, off: Boolean): Layers {
        val key = MaskKey(2, sizePx, sizePx, java.lang.Float.floatToRawIntBits(d), null, kotlin.math.round(frac * 1000f).toInt(), off)
        cache[key]?.let { return it }

        val lTrack = Layer(sizePx, sizePx); val lOn = Layer(sizePx, sizePx); val lOff = Layer(sizePx, sizePx)
        val stroke = sizePx * 0.07f
        val r = sizePx / 2f - stroke / 2 - d
        val c = sizePx / 2f
        val ps = localPaints.get()!!
        val oval = ps.oval.apply { set(c - r, c - r, c + r, c + r) }
        val line = ps.line.apply { strokeWidth = stroke; strokeCap = Paint.Cap.BUTT }
        lTrack.canvas().drawOval(oval, line)
        if (frac > 0f) {
            line.strokeCap = Paint.Cap.ROUND
            (if (off) lOff else lOn).canvas().drawArc(oval, -90f, frac * 360f, false, line)
        }
        return Layers(lTrack.bitmap, lOn.bitmap, lOff.bitmap, null).also { cache[key] = it }
    }
}
