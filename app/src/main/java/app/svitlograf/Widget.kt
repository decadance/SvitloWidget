package app.svitlograf

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.text.StaticLayout
import android.text.TextPaint
import android.util.SizeF
import android.util.TypedValue
import android.view.View
import android.widget.FrameLayout
import android.widget.RemoteViews
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The home-screen widget. Subclasses are presets in the widget picker: the same widget with a default size and look. */
open class Widget : AppWidgetProvider() {
    /** The size and look this provider stands for in the picker; null for the base widget. */
    open val preset: Pair<Compact.Bucket, Int>? = null

    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        if (ids.isNotEmpty()) {
            val localized = ctx.localized()
            val prefs = Prefs(localized)
            val feed = Store.load(localized)
            ids.forEach { update(localized, mgr, it, prefs, feed) }
        }
        Sync.schedulePeriodic(ctx)
        Alarms.reschedule(ctx)
    }

    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) {
        update(ctx, mgr, id)
    }

    override fun onDeleted(ctx: Context, ids: IntArray) {
        val prefs = Prefs(ctx)
        ids.forEach { prefs.unbindWidget(it) }
    }

    override fun onEnabled(ctx: Context) {
        Sync.schedulePeriodic(ctx)
        Sync.now(ctx)
        Previews.publish(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                Sync.now(ctx)
                updateAll(ctx)
            }
            // Result of requestPinAppWidget from the app: bind the new widget to the chosen address.
            ACTION_PINNED -> {
                val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
                val placeId = intent.getIntExtra(EXTRA_PLACE, -1)
                val prefs = Prefs(ctx)
                if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
                // The launcher may also show the config screen; whatever was picked there wins.
                var changed = false
                if (placeId > 0 && !prefs.isBound(widgetId)) { prefs.bindWidget(widgetId, placeId); changed = true }
                // Pinned from "Widget look": this widget gets that look for that size as its own.
                val bucket = Compact.Bucket.values().firstOrNull { it.key == intent.getStringExtra(EXTRA_BUCKET) }
                val look = intent.getIntExtra(EXTRA_LOOK, -1)
                if (bucket != null && look >= 0) {
                    prefs.setWidgetOverride(widgetId, bucket, look)
                    prefs.setPresetSeeded(widgetId)
                    changed = true
                }
                if (changed) update(ctx, AppWidgetManager.getInstance(ctx), widgetId)
            }
            else -> super.onReceive(ctx, intent)
        }
    }

    companion object {
        const val ACTION_REFRESH = "app.svitlograf.REFRESH"
        const val ACTION_PINNED = "app.svitlograf.PINNED"
        const val EXTRA_PLACE = "place"
        const val EXTRA_BUCKET = "look_bucket"
        const val EXTRA_LOOK = "look"
        private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

        fun update(ctx: Context, mgr: AppWidgetManager, widgetId: Int, prefs: Prefs = Prefs(ctx), feed: Feed? = Store.load(ctx)) {
            V2Widgets.kindOf(mgr, widgetId)?.let { V2Widgets.update(ctx.localized(), mgr, widgetId, it, prefs, feed); return }
            val place = prefs.placeForWidget(widgetId)
            val region = feed?.region(place?.region)
            val options = mgr.getAppWidgetOptions(widgetId)
            val style = lookFor(mgr, widgetId, prefs)
            val sizes = exactSizes(options)
            val views = if (Build.VERSION.SDK_INT < 31 || sizes.isEmpty()) {
                build(ctx, place, options, region = region, clickCode = widgetId, prefs = prefs, style = style)
            } else {
                // Android 12+: one layout per size the launcher really uses, so it never has to guess between
                // the portrait and landscape bounds (some launchers report a max height taller than the widget).
                val now = LocalDateTime.now(KYIV)
                val elapsed = SystemClock.elapsedRealtime()
                RemoteViews(sizes.associateWith { size ->
                    val opts = Bundle().apply {
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, size.width.toInt())
                        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, size.height.toInt())
                    }
                    build(ctx, place, opts, now, region, elapsed, widgetId, prefs, style)
                })
            }
            mgr.updateAppWidget(widgetId, views)
        }

        /** Sizes (dp) the launcher reports for this widget on Android 12+, at most a few distinct ones. */
        private fun exactSizes(options: Bundle?): List<SizeF> {
            if (Build.VERSION.SDK_INT < 31 || options == null) return emptyList()
            @Suppress("DEPRECATION")
            val list = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
            return list.filter { it.width > 0 && it.height > 0 }
                .distinctBy { it.width.toInt() to it.height.toInt() }
                .take(4)
        }

        /** Every provider: the base widget first, then the picker presets. */
        val providers: List<Class<out Widget>> = listOf(
            Widget::class.java, WidgetCountdown::class.java, WidgetDial::class.java, WidgetShape::class.java, WidgetRing::class.java,
            WidgetPill::class.java, WidgetColumn::class.java, WidgetBar::class.java, WidgetGlance::class.java, WidgetWide::class.java,
            WidgetStatus::class.java, WidgetDay::class.java, WidgetNext::class.java, WidgetPlaces::class.java,
        )
        private val presets: Map<String, Pair<Compact.Bucket, Int>?> by lazy {
            providers.associate { it.name to it.getDeclaredConstructor().newInstance().preset }
        }
        fun presetOf(cls: Class<out Widget>) = presets[cls.name]

        /** Providers kept out of the system picker (hide_from_picker): only the app pins them. */
        val hidden: Set<Class<out Widget>> = setOf(WidgetWide::class.java)

        /**
         * The provider to pin for this size and look: the preset for it if there is one, else any preset of that size (so the
         * launcher places it at that size), else the base widget (4×3).
         */
        fun pinTarget(b: Compact.Bucket, look: Int): Class<out Widget> =
            providers.firstOrNull { presetOf(it) == (b to look) }
                ?: providers.firstOrNull { presetOf(it)?.first == b }
                ?: Widget::class.java

        /** Ids of all widgets the user placed, whichever picker entry they came from. */
        fun allIds(ctx: Context, mgr: AppWidgetManager = AppWidgetManager.getInstance(ctx)): IntArray =
            providers.flatMap { mgr.getAppWidgetIds(ComponentName(ctx, it)).asList() }.toIntArray()

        /** The preset of the picker entry a widget was added from, if any. */
        fun presetFor(mgr: AppWidgetManager, widgetId: Int): Pair<Compact.Bucket, Int>? =
            // runCatching: some AppWidgetManager implementations throw for an id they don't know instead of returning null.
            runCatching { mgr.getAppWidgetInfo(widgetId) }.getOrNull()?.provider?.className?.let { presets[it] }

        /**
         * A widget's look per size: its own choice, else the app setting. A widget added from a preset gets the preset's look
         * as its own choice for that size the first time it is drawn, so "Same as in app" in its settings can still undo it.
         */
        fun lookFor(mgr: AppWidgetManager, widgetId: Int, prefs: Prefs): (Compact.Bucket) -> Int {
            presetFor(mgr, widgetId)?.let { (b, look) ->
                if (!prefs.presetSeeded(widgetId)) {
                    if (prefs.widgetOverride(widgetId, b) == null) prefs.setWidgetOverride(widgetId, b, look)
                    prefs.setPresetSeeded(widgetId)
                }
            }
            return { b -> prefs.widgetStyle(widgetId, b) }
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = allIds(ctx, mgr)
            if (ids.isEmpty()) return
            val localized = ctx.localized()
            val prefs = Prefs(localized)
            val feed = Store.load(localized)
            ids.forEach { update(localized, mgr, it, prefs, feed) }
        }

        fun build(
            context: Context,
            place: Place?,
            options: Bundle?,
            now: LocalDateTime = LocalDateTime.now(KYIV),
            region: RegionData? = Store.load(context)?.region(place?.region),
            elapsedNow: Long = SystemClock.elapsedRealtime(),
            clickCode: Int = 0,
            prefs: Prefs = Prefs(context),
            /** The look per size; by default widget [clickCode]'s own choice, else the app setting. */
            style: (Compact.Bucket) -> Int = { prefs.widgetStyle(clickCode, it) },
        ): RemoteViews {
            // WidgetFit's heights come from test fonts. The launcher inflates the widget with its own theme, whose default
            // font (Google Sans on Pixel) runs taller: ~8dp over on a 344dp widget. Lay the result out with the device's
            // fonts under the device default theme and, if it overflows, choose again for that much less height.
            Compact.build(context, place, options, now, region, elapsedNow, clickCode, prefs, style)?.let { return it }
            var slack = 0
            repeat(3) {
                val v = render(context, place, options, now, region, elapsedNow, clickCode, prefs, slack, style)
                val over = overflowDp(context, v, options) ?: return v
                if (over <= 0.5f) return v
                slack += kotlin.math.ceil(over).toInt() + 1
            }
            return render(context, place, options, now, region, elapsedNow, clickCode, prefs, slack, style)
        }

        private fun sizeDp(options: Bundle?): Pair<Int, Int> {
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
            return (if (minW > 0) minW else 340) to (if (maxH > 0) maxH else 260)
        }

        /** How many dp the laid-out widget is taller than its size, or null if it can't be measured here. */
        private fun overflowDp(context: Context, v: RemoteViews, options: Bundle?): Float? = runCatching {
            // Themed like a launcher, not like the app: views without their own font then get the system default one.
            val ctx = android.view.ContextThemeWrapper(context.applicationContext, android.R.style.Theme_DeviceDefault)
            val (w, h) = sizeDp(options)
            val d = ctx.resources.displayMetrics.density
            val root = v.apply(ctx, FrameLayout(ctx))
            root.measure(
                View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            root.measuredHeight / d - h
        }.getOrNull()

        private fun render(
            context: Context,
            place: Place?,
            options: Bundle?,
            now: LocalDateTime,
            region: RegionData?,
            elapsedNow: Long,
            clickCode: Int,
            prefs: Prefs,
            slackDp: Int,
            style: (Compact.Bucket) -> Int,
        ): RemoteViews {
            val ctx = context.localized()
            val group = place?.group
            val configured = region != null && group != null
            val snap = Snapshot.build(region, group, now)
            // A fresh SvitloBot fact wins over the schedule (then there is no schedule countdown).
            val actual = Facts.of(ctx, place, if (configured) snap.power else Power.UNKNOWN, configured)
            // Big widgets: the countdown as the hero (look 0) or in a pill (look 1).
            val heroStyle = style(Compact.Bucket.S43) == 0
            val v = RemoteViews(ctx.packageName, if (heroStyle) R.layout.widget_hero else R.layout.widget)
            val density = ctx.resources.displayMetrics.density

            val (widthDp, fullHeightDp) = sizeDp(options)
            val heightDp = fullHeightDp - slackDp

            fun dayLine(res: Int, day: DaySlots): String {
                val base = ctx.getString(res, Notifier.describe(ctx, day))
                return if (day.off.any { it }) ctx.getString(R.string.with_power_total, base, powerTotal(ctx, day)) else base
            }
            val lines = buildList {
                snap.today?.let { add(dayLine(R.string.intervals_today, it)) }
                snap.tomorrow?.let { add(dayLine(R.string.intervals_tomorrow, it)) }
            }
            val rows = if (configured) upcomingRows(ctx, snap, now) else emptyList()
            // Narrow widgets wrap the interval text and the emergency banner; count the lines they really take.
            val fontScale = ctx.resources.configuration.fontScale
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f * density * fontScale }
            val textWidth = ((widthDp - 32) * density).toInt().coerceAtLeast(1)
            fun screenLines(text: String) =
                StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth).build().lineCount
            val alertLines = if (snap.emergency && configured) screenLines(ctx.getString(R.string.emergency_banner)) else 0
            val fit = WidgetFit.choose(
                heightDp, widthDp, fontScale, lines.map(::screenLines), alertLines, rows.size, heroStyle,
            )

            // Header: with several addresses the widget says which one it shows.
            val multi = prefs.places.size > 1
            val title = when {
                place != null && multi && group != null -> ctx.getString(R.string.place_group_fmt, place.displayName(ctx), group)
                place != null && multi -> place.displayName(ctx)
                group != null -> ctx.getString(R.string.group_fmt, group)
                else -> ctx.getString(R.string.app_name)
            }
            val fetched = prefs.fetchedAt(region?.id, group)
            val stale = prefs.isStale(region?.id, group)
            val fresh = region != null && !stale
            val subtitle = if (fetched == 0L) title else
                ctx.getString(if (stale) R.string.updated_stale_fmt else R.string.updated_fmt, title, kyivStamp(fetched))

            when {
                !configured -> {
                    v.setTextViewText(R.id.status, ctx.getString(R.string.power_setup))
                    v.setImageViewResource(R.id.badge, R.drawable.badge_unknown)
                }
                actual.power == Power.ON -> {
                    v.setTextViewText(R.id.status, ctx.getString(R.string.power_on))
                    v.setImageViewResource(R.id.badge, R.drawable.badge_on)
                }
                actual.power == Power.OFF -> {
                    v.setTextViewText(R.id.status, ctx.getString(R.string.power_off))
                    v.setImageViewResource(R.id.badge, R.drawable.badge_off)
                }
                else -> {
                    v.setTextViewText(R.id.status, ctx.getString(R.string.power_unknown))
                    v.setImageViewResource(R.id.badge, R.drawable.badge_unknown)
                }
            }

            // Actual state from the address's SvitloBot channel, next to the scheduled one.
            val fact = if (configured) Svitlobot.state(ctx, place?.channel) else null
            if (fact == null) {
                v.setViewVisibility(R.id.fact, View.GONE)
            } else {
                val current = fact.on != null && fact.since != null &&
                    System.currentTimeMillis() - fact.checkedAt < Svitlobot.FRESH_MS
                // The status already follows a fresh fact: name the mismatch instead of a red warning.
                val mismatch = current && snap.power != Power.UNKNOWN && (snap.power == Power.ON) != fact.on && !actual.offSchedule
                val text = if (actual.offSchedule) "· " + ctx.getString(R.string.dev_short) else if (!current) ctx.getString(R.string.fact_unknown) else {
                    val dur = duration(ctx, kyivMillisBetween(fact.since!!, now).coerceAtLeast(0))
                    ctx.getString(if (fact.on == true) R.string.fact_on else R.string.fact_off, dur)
                }
                v.setTextViewText(R.id.fact, if (mismatch) "⚠ $text" else text)
                v.setTextColor(R.id.fact, ctx.getColor(if (mismatch) R.color.w_error else R.color.w_on_surface_variant))
                v.setViewVisibility(R.id.fact, View.VISIBLE)
            }

            // Next change: a pill with a live countdown, or a plain line under the status when there's no room.
            val next = snap.nextChange.takeIf { configured && snap.power != Power.UNKNOWN && !actual.offSchedule }
            val idle = when {
                !configured -> R.string.setup_hint
                snap.power == Power.UNKNOWN && fresh -> R.string.not_published
                snap.power == Power.UNKNOWN -> R.string.tap_refresh
                snap.tomorrow == null -> R.string.until_eod
                else -> R.string.no_change
            }
            if (next != null) {
                val midnight = next.toLocalDate() != now.toLocalDate() && next.hour == 0 && next.minute == 0
                val tomorrow = next.toLocalDate() != now.toLocalDate() && !midnight
                val time = if (midnight) "24:00" else next.format(hm)
                val on = snap.power == Power.ON
                val label = when {
                    heroStyle && on && !tomorrow -> R.string.next_off_at
                    heroStyle && on -> R.string.next_off_at_tomorrow
                    heroStyle && !tomorrow -> R.string.next_on_at
                    heroStyle -> R.string.next_on_at_tomorrow
                    fit.short && tomorrow -> R.string.next_until_tomorrow
                    fit.short -> R.string.next_until
                    on && !tomorrow -> R.string.next_off
                    on -> R.string.next_off_tomorrow
                    !tomorrow -> R.string.next_on
                    else -> R.string.next_on_tomorrow
                }
                v.setTextViewText(R.id.next_label, ctx.getString(label, time))
                v.setChronometer(R.id.countdown, elapsedNow + kyivMillisBetween(now, next), null, true)
                v.setChronometerCountDown(R.id.countdown, true)
                v.setViewVisibility(R.id.countdown, View.VISIBLE)
                val plain = when {
                    on && !tomorrow -> R.string.next_off_at
                    on -> R.string.next_off_at_tomorrow
                    !tomorrow -> R.string.next_on_at
                    else -> R.string.next_on_at_tomorrow
                }
                v.setTextViewText(R.id.subtitle, if (fit.pill) subtitle else ctx.getString(plain, time))
            } else {
                v.setViewVisibility(R.id.countdown, View.GONE)
                // Off schedule: "should be off until 18:00" instead of a countdown.
                val form = if (fit.short && !heroStyle) Facts.Form.SHORT else Facts.formFor(widthDp - 40)
                val pillText = Facts.note(ctx, actual, snap.nextChange, now, form) ?: ctx.getString(idle)
                v.setTextViewText(R.id.next_label, pillText)
                v.setTextViewText(R.id.subtitle, if (fit.pill || !configured) subtitle else Facts.note(ctx, actual, snap.nextChange, now, Facts.formFor(widthDp - 120)) ?: ctx.getString(idle))
            }
            v.setViewVisibility(R.id.pill, if (fit.pill) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.refresh, if (fit.refresh) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.badge, if (fit.badge) View.VISIBLE else View.GONE)
            if (fit.hero) {
                v.setTextViewTextSize(R.id.status, TypedValue.COMPLEX_UNIT_SP, 30f)
                if (!heroStyle) {
                    v.setTextViewTextSize(R.id.next_label, TypedValue.COMPLEX_UNIT_SP, 16f)
                    v.setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_SP, 16f)
                }
            }
            // Texts from the layout XML would be resolved by the launcher in the system language, not the app's.
            v.setTextViewText(R.id.alert, ctx.getString(R.string.emergency_banner))
            v.setTextViewText(R.id.upcoming_title, ctx.getString(R.string.upcoming_title))
            v.setViewVisibility(R.id.alert, if (snap.emergency && configured && fit.alert) View.VISIBLE else View.GONE)
            if (snap.emergency && configured && !fit.alert) v.setTextViewText(R.id.subtitle, ctx.getString(R.string.notif_emergency_on))

            if (configured && fit.timeline) {
                val labels = Timeline.Labels(ctx.getString(R.string.today), ctx.getString(R.string.tomorrow), ctx.getString(R.string.no_schedule_yet))
                val l = Timeline.render(
                    ((widthDp - 32) * density).toInt(), density, snap.today, snap.tomorrow, now,
                    fit.rows == 2, fit.labels, fit.scale, labels, fit.barDp,
                )
                fun layer(id: Int, bmp: Bitmap?) {
                    if (bmp != null) { v.setImageViewBitmap(id, bmp); v.setViewVisibility(id, View.VISIBLE) }
                    else v.setViewVisibility(id, View.GONE)
                }
                layer(R.id.tl_track, l.track)
                layer(R.id.tl_on, l.on)
                layer(R.id.tl_off, l.off)
                layer(R.id.tl_text, l.text)
                layer(R.id.tl_marker, l.marker)
                v.setViewVisibility(R.id.timeline, View.VISIBLE)
            } else {
                v.setViewVisibility(R.id.timeline, View.GONE)
            }

            v.setTextViewText(R.id.intervals, lines.take(fit.lines).joinToString("\n"))
            v.setViewVisibility(R.id.intervals, if (fit.lines == 0 || !configured) View.GONE else View.VISIBLE)

            // Tall widgets: the upcoming outages as a list instead of empty space.
            v.removeAllViews(R.id.upcoming)
            rows.take(fit.list).forEach { r ->
                val row = RemoteViews(ctx.packageName, R.layout.widget_row)
                if (fit.rowExtra > 0) {
                    val pad = ((6 + fit.rowExtra / 2) * density).toInt()
                    val side = (12 * density).toInt()
                    row.setViewPadding(R.id.row_root, side, pad, side, pad)
                }
                row.setTextViewText(R.id.row_day, r.day)
                row.setTextViewText(R.id.row_time, r.time)
                row.setTextViewText(R.id.row_duration, r.duration)
                row.setViewVisibility(R.id.row_dot, if (r.outage) View.VISIBLE else View.INVISIBLE)
                if (!r.outage) row.setTextColor(R.id.row_time, ctx.getColor(R.color.w_on_surface_variant))
                v.addView(R.id.upcoming, row)
            }
            val showList = fit.list > 0 && configured
            v.setViewVisibility(R.id.upcoming_title, if (showList) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.upcoming, if (showList) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.spacer, if (showList) View.VISIBLE else View.GONE)

            val open = Intent(ctx, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { place?.let { putExtra(MainActivity.EXTRA_PLACE, it.id) } }
            // android.R.id.background lets Android 12+ animate the app opening out of the widget.
            v.setOnClickPendingIntent(
                android.R.id.background,
                PendingIntent.getActivity(ctx, clickCode, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            v.setOnClickPendingIntent(
                R.id.refresh,
                PendingIntent.getBroadcast(ctx, 1, Intent(ctx, Widget::class.java).setAction(ACTION_REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            return v
        }

        class Row(val day: String, val time: String, val duration: String, val outage: Boolean)

        /** Outages still ahead (or going on), then a line about tomorrow if its schedule isn't known. */
        fun upcomingRows(ctx: Context, snap: Snapshot, now: LocalDateTime): List<Row> {
            val today = now.toLocalDate()
            val ahead = Logic.intervals(listOfNotNull(snap.today, snap.tomorrow)).filter { it.end.isAfter(now) }
            val rows = mutableListOf<Row>()
            if (snap.today != null && ahead.none { it.start.toLocalDate() == today }) {
                rows += Row(ctx.getString(R.string.today), ctx.getString(R.string.row_no_more), "", false)
            }
            ahead.forEach { iv ->
                val day = iv.start.toLocalDate()
                val label = when {
                    !iv.start.isAfter(now) -> ctx.getString(R.string.now_label)
                    day == today -> ctx.getString(R.string.today)
                    else -> ctx.getString(R.string.tomorrow)
                }
                rows += if (iv.open) Row(label, ctx.getString(R.string.span_open, Logic.hm(iv.start, day)), "", true)
                else Row(label, "${Logic.hm(iv.start, day)}–${Logic.hm(iv.end, day)}", duration(ctx, kyivMillisBetween(iv.start, iv.end)), true)
            }
            when {
                snap.tomorrow == null && snap.today != null -> rows += Row(ctx.getString(R.string.tomorrow), ctx.getString(R.string.no_schedule_yet), "", false)
                snap.tomorrow != null && Logic.intervals(listOf(snap.tomorrow)).isEmpty() ->
                    rows += Row(ctx.getString(R.string.tomorrow), ctx.getString(R.string.no_outages), "", false)
            }
            return rows
        }

        /** Hours with power by the schedule, e.g. "13 h 30 min". */
        fun powerTotal(ctx: Context, day: DaySlots): String = duration(ctx, day.off.count { !it } * 30 * 60_000L)

        fun duration(ctx: Context, ms: Long): String {
            val m = (ms / 60_000).toInt()
            return when {
                m % 60 == 0 -> ctx.getString(R.string.dur_h, m / 60)
                m < 60 -> ctx.getString(R.string.dur_m, m)
                else -> ctx.getString(R.string.dur_hm, m / 60, m % 60)
            }
        }
    }
}

/**
 * Picks what fits into the widget. Launchers only offer whole grid cells, so instead of fixed tiers:
 * - tall: the upcoming outages as a list, and thicker bars with whatever is left;
 * - medium: parts are dropped one by one — tomorrow's interval text, the hour scale, the tomorrow
 *   bar, the bar labels and finally today's interval text;
 * - short: the timeline goes, then the countdown pill (the next switch moves under the status);
 * - narrow: a shorter countdown label ("until 18:00 · 2:01:15").
 */
object WidgetFit {
    data class Fit(
        val rows: Int,
        val labels: Boolean,
        val scale: Boolean,
        val lines: Int,
        val list: Int = 0,
        val barDp: Float = Timeline.BAR_DP,
        val timeline: Boolean = true,
        val pill: Boolean = true,
        val short: Boolean = false,
        val alert: Boolean = true,
        /** Extra vertical padding per list row, dp. */
        val rowExtra: Float = 0f,
        /** Bigger status and countdown for tall widgets. */
        val hero: Boolean = false,
        val refresh: Boolean = true,
        val badge: Boolean = true,
    )

    // Heights in dp, measured from the layouts with real fonts (see WidgetFitTest); text parts grow with font size.
    private const val PADDING = 32f
    private const val PILL_MARGIN = 10f
    private const val TIMELINE_MARGIN = 10f
    private const val LINES_MARGIN = 6f
    private const val LIST_MARGINS = 12f + 6f
    private const val MAX_BAR = 26f
    private const val MAX_ROW_EXTRA = 10f
    private const val NO_REFRESH = 300
    private const val NO_BADGE = 230
    private const val NARROW_TEXT = 260f
    /** Hero status (30sp instead of 22sp) and countdown (16sp instead of 14sp) cost this much more height. */
    const val HERO_EXTRA = 13f

    /** [lineCounts]: screen lines each interval text ("Today: …", "Tomorrow: …") takes; [alertLines]: the emergency banner's. */
    fun choose(heightDp: Int, widthDp: Int, fontScale: Float, lineCounts: List<Int>, alertLines: Int, listCount: Int = 0, heroPill: Boolean = false): Fit {
        val fs = fontScale.coerceAtLeast(0.85f)
        // "Back at 14:30 · in 1:48:55" needs ~260dp at normal font size.
        val short = widthDp - PADDING < NARROW_TEXT * fs
        val header = 14f + 33f * fs
        // Big-countdown look: a label line over a 44sp countdown instead of the pill.
        val pill = PILL_MARGIN + if (heroPill) 71f * fs else 12f + 21f * fs
        val line = 15.7f * fs + 2f
        val alertH = if (alertLines > 0) 8f + alertLines * line else 0f
        val listTitle = 16.4f * fs
        val row = 16f + 19.4f * fs
        val top = heightDp - PADDING - header
        val refresh = widthDp >= NO_REFRESH
        val badge = widthDp >= NO_BADGE
        fun Fit.header() = copy(short = short, refresh = refresh, badge = badge)

        if (top < pill) return Fit(1, false, false, 0, timeline = false, pill = false, alert = false).header()
        // A tiny widget swaps the emergency banner for a short note under the status.
        if (top < pill + alertH) return Fit(1, false, false, 0, timeline = false, alert = false).header()
        val room = top - pill - alertH - TIMELINE_MARGIN
        if (room < Timeline.heightDp(1, false)) return Fit(1, false, false, 0, timeline = false).header()

        fun linesH(n: Int) = if (n == 0) 0f else LINES_MARGIN + lineCounts.take(n).sum() * line
        val all = lineCounts.size
        val today = minOf(all, 1)

        val full = Timeline.heightDp(2, true)
        // With the list, the interval lines stay above it while they fit; tomorrow's goes first.
        for (n in listOf(all, today, 0).distinct()) {
            val listSpace = room - full - LIST_MARGINS - listTitle - linesH(n)
            val listRows = minOf(listCount, (listSpace / row).toInt().coerceAtLeast(0))
            // The big-countdown look takes one row rather than leave the bottom empty.
            if (listCount > 0 && listRows >= (if (heroPill) 1 else minOf(listCount, 2))) {
                // Space left after the list goes, in turn, to thicker bars, roomier rows and a bigger status.
                var left = listSpace - listRows * row
                val bar = (Timeline.BAR_DP + left / 2).coerceAtMost(MAX_BAR)
                left -= (bar - Timeline.BAR_DP) * 2
                val extra = (left / listRows).coerceIn(0f, MAX_ROW_EXTRA)
                left -= extra * listRows
                val hero = left >= HERO_EXTRA * fs
                return Fit(2, true, true, n, list = listRows, barDp = bar, rowExtra = extra, hero = hero).header()
            }
        }

        val candidates = listOf(
            Fit(2, true, true, all),
            Fit(2, true, false, all),
            Fit(2, true, true, today),
            Fit(2, true, false, today),
            Fit(1, true, true, today),
            Fit(1, false, false, today),
            Fit(1, false, false, 0),
        )
        return (candidates.firstOrNull { Timeline.heightDp(it.rows, it.scale) + linesH(it.lines) <= room } ?: candidates.last())
            .header()
    }
}

class WidgetCountdown : Widget() { override val preset = Compact.Bucket.S22 to 1 }
class WidgetDial : Widget() { override val preset = Compact.Bucket.S22 to 0 }
class WidgetShape : Widget() { override val preset = Compact.Bucket.S11 to 0 }
class WidgetRing : Widget() { override val preset = Compact.Bucket.S11 to 1 }
class WidgetPill : Widget() { override val preset = Compact.Bucket.S21 to 2 }
class WidgetColumn : Widget() { override val preset = Compact.Bucket.S12 to 1 }
class WidgetBar : Widget() { override val preset = Compact.Bucket.S41 to 0 }
class WidgetGlance : Widget() { override val preset = Compact.Bucket.S41 to 1 }
/** 4×2 for "Add to home screen" in the app; hidden from the picker. */
class WidgetWide : Widget() { override val preset = Compact.Bucket.S42 to 2 }
