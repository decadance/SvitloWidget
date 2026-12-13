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
import java.time.format.DateTimeFormatter
import java.util.Locale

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

    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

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
        val group = place?.group
        val configured = region != null && group != null
        val snap = Snapshot.build(region, group, now)
        // A fresh SvitloBot fact wins over the schedule (then there is no schedule countdown).
        val actual = Facts.of(ctx, place, if (configured) snap.power else Power.UNKNOWN, configured)
        val state = actual.power
        fun pick(on: Int, off: Int, unknown: Int) = when (state) { Power.ON -> on; Power.OFF -> off; else -> unknown }

        // Texts. Every visible text is set here: layout XML text would be resolved in the system language, not the app's.
        if (layout == R.layout.widget_c22c) {
            v.setTextViewText(R.id.t_today, ctx.getString(R.string.today))
            v.setTextViewText(R.id.t_tomorrow, ctx.getString(R.string.tomorrow))
        }
        v.setTextViewText(R.id.status, ctx.getString(if (!configured) R.string.power_setup else pick(R.string.power_on, R.string.power_off, R.string.power_unknown)))
        val next = snap.nextChange.takeIf { configured && snap.power != Power.UNKNOWN && !actual.offSchedule }
        if (actual.offSchedule) {
            // Off schedule: the long note where a line is wide enough, "не за графіком" in the small looks.
            val short = Facts.note(ctx, actual, snap.nextChange, now, short = true).orEmpty()
            // The 4×2 ring leaves only the column beside it.
            val labelW = if (layout == R.layout.widget_c42b) w - h - 30 else w - 100
            v.setTextViewText(R.id.label, Facts.note(ctx, actual, snap.nextChange, now, Facts.formFor(labelW)).orEmpty())
            if (layout == R.layout.widget_c21a && w < 200) v.setTextViewTextSize(R.id.until, android.util.TypedValue.COMPLEX_UNIT_SP, 11f)
            listOf(R.id.verb2, R.id.until).forEach { v.setTextViewText(it, short) }
            v.setTextViewText(R.id.verb, "")
            v.setTextViewText(R.id.at, "—")
            v.setViewVisibility(R.id.countdown, View.GONE)
        } else if (next != null) {
            val midnight = next.toLocalDate() != now.toLocalDate() && next.hour == 0 && next.minute == 0
            val tomorrow = next.toLocalDate() != now.toLocalDate() && !midnight
            val time = if (midnight) "24:00" else next.format(hm)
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
            val idle = ctx.getString(when {
                !configured -> R.string.v2_not_set_short
                // The status already says there is no schedule; the long wording is cut in every compact look.
                snap.power == Power.UNKNOWN -> R.string.v2_no_schedule_short
                // No change before midnight and tomorrow isn't out: the short wording, the long one is cut here too.
                snap.tomorrow == null -> R.string.v2_until_eod_short
                else -> R.string.no_change
            })
            listOf(R.id.label, R.id.verb, R.id.verb2, R.id.until).forEach { v.setTextViewText(it, idle) }
            v.setTextViewText(R.id.verb, "")
            v.setTextViewText(R.id.at, "—")
            v.setViewVisibility(R.id.countdown, View.GONE)
        }
        // Narrow 2×1 pill: "до 10:30" and the countdown don't both fit; the countdown stays.
        if (layout == R.layout.widget_c21a && next != null && !actual.offSchedule && w < 200) v.setViewVisibility(R.id.until, View.GONE)
        val fetched = prefs.fetchedAt(region?.id, group)
        val title = if (group != null) ctx.getString(R.string.group_fmt, group) else ctx.getString(R.string.app_name)
        val stale = prefs.isStale(region?.id, group)
        v.setTextViewText(R.id.subtitle, if (fetched == 0L) title else
            ctx.getString(if (stale) R.string.updated_stale_fmt else R.string.updated_fmt, title, kyivStamp(fetched)))
        snap.today?.let { v.setTextViewText(R.id.intervals, ctx.getString(R.string.intervals_today, Notifier.describe(ctx, it))) }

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
        v.setImageViewResource(R.id.icon, icon)
        when (layout) {
            R.layout.widget_c11a -> v.setColorStateList(R.id.countdown, "setTextColor", onContainer)
            R.layout.widget_c11c -> {
                v.setInt(android.R.id.background, "setBackgroundResource", pick(R.drawable.c_tile_on, R.drawable.c_tile_off, R.drawable.c_tile_unknown))
                v.setColorStateList(R.id.verb, "setTextColor", onContainer)
                v.setColorStateList(R.id.at, "setTextColor", onContainer)
            }
            R.layout.widget_c21c -> {
                v.setInt(android.R.id.background, "setBackgroundResource", pick(R.drawable.c_pill_on, R.drawable.c_pill_off, R.drawable.c_pill_unknown))
                v.setInt(R.id.dot, "setBackgroundResource", pick(R.drawable.c_dot_on, R.drawable.c_dot_off, R.drawable.c_dot_unknown))
                v.setColorStateList(R.id.until, "setTextColor", onContainer)
                v.setColorStateList(R.id.countdown, "setTextColor", onContainer)
            }
            R.layout.widget_c22c -> {
                v.setInt(R.id.chip, "setBackgroundResource", pick(R.drawable.c_pill_on, R.drawable.c_pill_off, R.drawable.c_pill_unknown))
                v.setColorStateList(R.id.status, "setTextColor", onContainer)
            }
        }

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
        val ids = when (prefix) {
            "m" -> listOf(R.id.m_track, R.id.m_on, R.id.m_off, R.id.m_marker)
            else -> listOf(R.id.n_track, R.id.n_on, R.id.n_off, R.id.n_marker)
        }
        listOf(l.track, l.on, l.off, l.marker).zip(ids).forEach { (bmp, id) ->
            if (bmp != null) { v.setImageViewBitmap(id, bmp); v.setViewVisibility(id, View.VISIBLE) }
            else v.setViewVisibility(id, View.GONE)
        }
    }
}

/** ALPHA_8 masks for bars and rings; the layout tints each layer. */
object Masks {
    class Layers(val track: Bitmap?, val on: Bitmap?, val off: Bitmap?, val marker: Bitmap?)

    private const val PAST_ALPHA = 100

    private class Set(w: Int, h: Int) {
        val track = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val on = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val off = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        val marker = Bitmap.createBitmap(w, h, Bitmap.Config.ALPHA_8)
        var usedTrack = false; var usedOn = false; var usedOff = false; var usedMarker = false
        fun layers() = Layers(track.takeIf { usedTrack }, on.takeIf { usedOn }, off.takeIf { usedOff }, marker.takeIf { usedMarker })
    }

    /** Runs of equal slots as (startHour, endHour, off). */
    private fun runs(day: DaySlots): List<Triple<Float, Float, Boolean>> {
        val out = mutableListOf<Triple<Float, Float, Boolean>>()
        var start = 0
        for (i in 1..day.off.size) {
            if (i == day.off.size || day.off[i] != day.off[start]) {
                out += Triple(start / 2f, i / 2f, day.off[start]); start = i
            }
        }
        return out
    }

    private fun paint(alpha: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.alpha = alpha }
    private val clear = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    fun bar(wPx: Int, hPx: Int, d: Float, day: DaySlots?, nowH: Float?, vertical: Boolean): Layers {
        val s = Set(wPx, hPx)
        val len = (if (vertical) hPx else wPx).toFloat()
        val cross = (if (vertical) wPx else hPx).toFloat()
        val thick = (cross - 6 * d).coerceAtLeast(4 * d)
        val c0 = (cross - thick) / 2
        val gap = 2 * d
        fun rect(a: Float, b: Float) = if (vertical) RectF(c0, a, c0 + thick, b) else RectF(a, c0, b, c0 + thick)
        fun pos(hh: Float) = hh / 24f * len
        if (day == null) {
            Canvas(s.track).drawRoundRect(rect(0f, len), thick / 2, thick / 2, paint()); s.usedTrack = true
            return s.layers()
        }
        val nowPos = nowH?.let(::pos)
        runs(day).forEach { (a, b, off) ->
            val bmp = if (off) s.off else s.on
            if (off) s.usedOff = true else s.usedOn = true
            val r = rect(pos(a) + if (a > 0) gap / 2 else 0f, pos(b) - if (b < 24) gap / 2 else 0f)
            val c = Canvas(bmp)
            if (nowPos == null) { c.drawRoundRect(r, thick / 2, thick / 2, paint()); return@forEach }
            // Skip a past or future part shorter than the bar is thick: it would be a stub next to the marker.
            val a0 = if (vertical) r.top else r.left
            val b0 = if (vertical) r.bottom else r.right
            val past = (nowPos - a0).coerceIn(0f, b0 - a0)
            if (past >= thick) {
                c.save(); if (vertical) c.clipRect(0f, 0f, cross, nowPos) else c.clipRect(0f, 0f, nowPos, cross)
                c.drawRoundRect(r, thick / 2, thick / 2, paint(PAST_ALPHA)); c.restore()
            }
            if (b0 - a0 - past >= thick) {
                c.save(); if (vertical) c.clipRect(0f, nowPos, cross, len) else c.clipRect(nowPos, 0f, len, cross)
                c.drawRoundRect(r, thick / 2, thick / 2, paint()); c.restore()
            }
        }
        if (nowPos != null) {
            val mw = 3 * d
            val m = if (vertical) RectF(0f, nowPos - mw / 2, cross, nowPos + mw / 2) else RectF(nowPos - mw / 2, 0f, nowPos + mw / 2, cross)
            val hole = if (vertical) RectF(0f, nowPos - mw / 2 - 2 * d, cross, nowPos + mw / 2 + 2 * d)
                else RectF(nowPos - mw / 2 - 2 * d, 0f, nowPos + mw / 2 + 2 * d, cross)
            listOf(s.on, s.off).forEach { Canvas(it).drawRect(hole, clear) }
            Canvas(s.marker).drawRoundRect(m, mw / 2, mw / 2, paint()); s.usedMarker = true
        }
        return s.layers()
    }

    fun ring(sizePx: Int, d: Float, day: DaySlots?, nowH: Float?): Layers {
        val s = Set(sizePx, sizePx)
        val stroke = sizePx * 0.075f
        val r = sizePx / 2f - stroke * 1.1f
        val c = sizePx / 2f
        val oval = RectF(c - r, c - r, c + r, c + r)
        fun line(alpha: Int = 255) = paint(alpha).apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        if (day == null) {
            Canvas(s.track).drawOval(oval, line().apply { strokeCap = Paint.Cap.BUTT }); s.usedTrack = true
            return s.layers()
        }
        val capDeg = Math.toDegrees(((stroke / 2 + d) / r).toDouble()).toFloat()
        // A past or future part shorter than this would show as a stub next to the "now" dot.
        val minDeg = Math.toDegrees((1.5f * stroke / r).toDouble()).toFloat()
        val nowDeg = nowH?.let { it / 24f * 360f - 90f }
        val wedge = nowDeg?.let { Path().apply { moveTo(c, c); arcTo(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), -90f, it + 90f); close() } }
        runs(day).forEach { (a, b, off) ->
            val start = a / 24f * 360f - 90f + capDeg
            val sweep = (b - a) / 24f * 360f - 2 * capDeg
            if (sweep <= 0) return@forEach
            val cv = Canvas(if (off) s.off else s.on)
            if (off) s.usedOff = true else s.usedOn = true
            if (wedge == null) { cv.drawArc(oval, start, sweep, false, line()); return@forEach }
            val past = (nowDeg - start).coerceIn(0f, sweep)
            if (past >= minDeg) { cv.save(); cv.clipPath(wedge); cv.drawArc(oval, start, sweep, false, line(PAST_ALPHA)); cv.restore() }
            if (sweep - past >= minDeg) { cv.save(); cv.clipOutPath(wedge); cv.drawArc(oval, start, sweep, false, line()); cv.restore() }
        }
        if (nowDeg != null) {
            val rad = Math.toRadians(nowDeg.toDouble())
            val x = c + r * Math.cos(rad).toFloat(); val y = c + r * Math.sin(rad).toFloat()
            listOf(s.on, s.off).forEach { Canvas(it).drawCircle(x, y, stroke * 1.05f, clear) }
            Canvas(s.marker).drawCircle(x, y, stroke * 0.7f, paint()); s.usedMarker = true
        }
        return s.layers()
    }

    fun progress(sizePx: Int, d: Float, frac: Float, off: Boolean): Layers {
        val s = Set(sizePx, sizePx)
        val stroke = sizePx * 0.07f
        val r = sizePx / 2f - stroke / 2 - d
        val c = sizePx / 2f
        val oval = RectF(c - r, c - r, c + r, c + r)
        val line = paint().apply { style = Paint.Style.STROKE; strokeWidth = stroke; strokeCap = Paint.Cap.ROUND }
        Canvas(s.track).drawOval(oval, Paint(line).apply { strokeCap = Paint.Cap.BUTT }); s.usedTrack = true
        if (frac > 0f) {
            Canvas(if (off) s.off else s.on).drawArc(oval, -90f, frac * 360f, false, line)
            if (off) s.usedOff = true else s.usedOn = true
        }
        return s.layers()
    }
}
