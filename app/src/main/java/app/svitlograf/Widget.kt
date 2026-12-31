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
import java.util.concurrent.ConcurrentHashMap

internal fun Snapshot.widgetIntervals(ctx: Context, day: DaySlots) =
    Logic.formatDay(day) ?: ctx.getString(if (warning == null) R.string.no_outages else R.string.no_planned_outages)

/** Reset text overrides when the launcher reuses a view after an emergency. */
internal fun RemoteViews.fitEmergency(
    ctx: Context, id: Int, emergency: Boolean, widthDp: Int, sizeSp: Int, wrap: Boolean = false,
) {
    setInt(id, "setMaxLines", if (wrap) 2 else 1)
    if (!emergency) {
        setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, sizeSp.toFloat())
        setContentDescription(id, null)
        return
    }
    val label = ctx.getString(R.string.warn_emergency)
    val metrics = ctx.resources.displayMetrics
    val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = V2.sans(600) }
    val width = widthDp * metrics.density * 0.94f
    val first = label.substringBeforeLast(' ')
    val last = label.substringAfterLast(' ')
    val size = (sizeSp downTo 9).firstOrNull {
        paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, it.toFloat(), metrics)
        paint.measureText(label) <= width || (wrap && maxOf(paint.measureText(first), paint.measureText(last)) <= width)
    }
    setTextViewTextSize(id, TypedValue.COMPLEX_UNIT_SP, (size ?: sizeSp).toFloat())
    setTextViewText(id, when {
        size == null -> "⚠"
        wrap && paint.measureText(label) > width -> "$first\n$last"
        else -> label
    })
    setContentDescription(id, label)
}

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
        Sync.now(ctx, "widget_request")
        Previews.publish(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                Sync.now(ctx, "widget_request")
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

        private data class SlackKey(
            val lang: String, val density: Float, val fontScale: Float, val heroStyle: Boolean,
            val w: Int, val h: Int, val configured: Boolean, val offSchedule: Boolean,
            val hasFact: Boolean, val hasNext: Boolean, val alertLines: Int,
            val lineCount0: Int, val lineCount1: Int, val rowCount: Int,
        )

        private val slackCache = ConcurrentHashMap<SlackKey, Int>()
        @Volatile private var measureCtx: Pair<Context, android.view.ContextThemeWrapper>? = null

        private fun themedMeasureContext(context: Context): android.view.ContextThemeWrapper {
            val app = context.applicationContext
            measureCtx?.takeIf { it.first === app }?.let { return it.second }
            return android.view.ContextThemeWrapper(app, android.R.style.Theme_DeviceDefault).also {
                measureCtx = app to it
            }
        }

        fun update(ctx: Context, mgr: AppWidgetManager, widgetId: Int, prefs: Prefs = Prefs(ctx), feed: Feed? = Store.load(ctx)) {
            V2Widgets.kindOf(mgr, widgetId)?.let { V2Widgets.update(ctx.localized(), mgr, widgetId, it, prefs, feed); return }
            updateClassic(ctx, mgr, widgetId, presetFor(mgr, widgetId), prefs, feed)
        }

        private fun updateClassic(
            ctx: Context, mgr: AppWidgetManager, widgetId: Int,
            preset: Pair<Compact.Bucket, Int>?, prefs: Prefs, feed: Feed?,
        ) {
            val place = prefs.placeForWidget(widgetId)
            val region = feed?.region(place?.region)
            val options = mgr.getAppWidgetOptions(widgetId)
            val style = lookForPreset(preset, widgetId, prefs)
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
        fun lookFor(mgr: AppWidgetManager, widgetId: Int, prefs: Prefs): (Compact.Bucket) -> Int =
            lookForPreset(presetFor(mgr, widgetId), widgetId, prefs)

        private fun lookForPreset(preset: Pair<Compact.Bucket, Int>?, widgetId: Int, prefs: Prefs): (Compact.Bucket) -> Int {
            preset?.let { (b, look) ->
                if (!prefs.presetSeeded(widgetId)) {
                    if (prefs.widgetOverride(widgetId, b) == null) prefs.setWidgetOverride(widgetId, b, look)
                    prefs.setPresetSeeded(widgetId)
                }
            }
            return { b -> prefs.widgetStyle(widgetId, b) }
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            var localized: Context? = null
            var prefs: Prefs? = null
            var feed: Feed? = null
            for (cls in providers) {
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, cls))
                if (ids.isEmpty()) continue
                val loc = localized ?: ctx.localized().also { localized = it }
                val pr = prefs ?: Prefs(loc).also { prefs = it }
                val fd = feed ?: Store.load(loc).also { feed = it }
                val v2Kind = V2Widgets.kindOfClass(cls)
                val preset = presetOf(cls)
                for (id in ids) {
                    if (v2Kind != null) V2Widgets.update(loc, mgr, id, v2Kind, pr, fd)
                    else updateClassic(loc, mgr, id, preset, pr, fd)
                }
            }
        }

        private class Prepared(
            val ctx: Context,
            val place: Place?,
            val region: RegionData?,
            val group: String?,
            val configured: Boolean,
            val snap: Snapshot,
            val actual: Actual,
            val heroStyle: Boolean,
            val density: Float,
            val fontScale: Float,
            val widthDp: Int,
            val fullHeightDp: Int,
            val lines: List<String>,
            val lineCounts: List<Int>,
            val rows: List<Row>,
            val alertLines: Int,
            val subtitle: String,
            val fresh: Boolean,
            val fact: Svitlobot.State?,
            val next: LocalDateTime?,
            val idle: Int,
            val openPi: PendingIntent,
            val refreshPi: PendingIntent,
            val slackKey: SlackKey,
        )

        private fun prepare(
            context: Context,
            place: Place?,
            options: Bundle?,
            now: LocalDateTime,
            region: RegionData?,
            clickCode: Int,
            prefs: Prefs,
            style: (Compact.Bucket) -> Int,
        ): Prepared {
            val ctx = context.localized()
            val group = place?.group
            val configured = place?.configured == true
            val snap = prefs.displaySnapshot(region, group, now)
            // A fresh SvitloBot fact wins over the schedule (then there is no schedule countdown).
            val actual = Facts.of(ctx, place, if (configured) snap.power else Power.UNKNOWN, configured, now.atZone(KYIV).toInstant().toEpochMilli())
            // Big widgets: the countdown as the hero (look 0) or in a pill (look 1).
            val heroStyle = style(Compact.Bucket.S43) == 0
            val density = ctx.resources.displayMetrics.density
            val (widthDp, fullHeightDp) = sizeDp(options)

            fun dayLine(res: Int, day: DaySlots): String {
                val base = ctx.getString(res, snap.widgetIntervals(ctx, day))
                return if (day.off.any { it }) ctx.getString(R.string.with_power_total, base, powerTotal(ctx, day)) else base
            }
            val lines = ArrayList<String>(2)
            snap.today?.let { lines.add(dayLine(R.string.intervals_today, it)) }
            snap.tomorrow?.let { lines.add(dayLine(R.string.intervals_tomorrow, it)) }
            val rows = if (configured) upcomingRows(ctx, snap, now) else emptyList()
            // Narrow widgets wrap the interval text and the emergency banner; count the lines they really take.
            val fontScale = ctx.resources.configuration.fontScale
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 12.5f * density * fontScale }
            val textWidth = ((widthDp - 32) * density).toInt().coerceAtLeast(1)
            val fastLimit = textWidth * 0.92f
            fun screenLines(text: String): Int {
                if (text.indexOf('\n') < 0 && paint.measureText(text) <= fastLimit) return 1
                return StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth).build().lineCount
            }
            val lineCounts = ArrayList<Int>(lines.size)
            for (i in lines.indices) lineCounts.add(screenLines(lines[i]))
            val alertLines = if (snap.emergency && configured) screenLines(ctx.getString(R.string.emergency_banner)) else 0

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
            val fact = if (configured) Svitlobot.state(ctx, place?.channel) else null
            val next = snap.nextChange.takeIf { configured && snap.power != Power.UNKNOWN && !actual.offSchedule }
            val idle = when {
                !configured -> R.string.setup_hint
                snap.warning != null && (snap.emergency || snap.today != null) -> snap.warning.short
                snap.power == Power.UNKNOWN && fresh -> R.string.not_published
                snap.power == Power.UNKNOWN -> R.string.tap_refresh
                snap.tomorrow == null -> R.string.until_eod
                else -> R.string.no_change
            }
            val open = Intent(ctx, HomeActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .apply { place?.let { putExtra(MainActivity.EXTRA_PLACE, it.id) } }
            val openPi = PendingIntent.getActivity(ctx, clickCode, open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val refreshPi = PendingIntent.getBroadcast(ctx, 1, Intent(ctx, Widget::class.java).setAction(ACTION_REFRESH), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val key = SlackKey(
                ctx.lang(), density, fontScale, heroStyle, widthDp, fullHeightDp, configured, actual.offSchedule,
                fact != null, next != null, alertLines,
                lineCounts.getOrElse(0) { 0 }, lineCounts.getOrElse(1) { 0 }, rows.size,
            )
            return Prepared(
                ctx, place, region, group, configured, snap, actual, heroStyle, density, fontScale,
                widthDp, fullHeightDp, lines, lineCounts, rows, alertLines, subtitle, fresh, fact,
                next, idle, openPi, refreshPi, key,
            )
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
            val prep = prepare(context, place, options, now, region, clickCode, prefs, style)
            slackCache[prep.slackKey]?.let { return render(prep, now, elapsedNow, it) }
            var slack = 0
            repeat(3) {
                val v = render(prep, now, elapsedNow, slack)
                val over = overflowDp(context, v, prep.widthDp, prep.fullHeightDp) ?: return v
                if (over <= 0.5f) {
                    if (slackCache.size > 256) slackCache.clear()
                    slackCache[prep.slackKey] = slack
                    return v
                }
                slack += kotlin.math.ceil(over).toInt() + 1
            }
            if (slackCache.size > 256) slackCache.clear()
            slackCache[prep.slackKey] = slack
            return render(prep, now, elapsedNow, slack)
        }

        private fun sizeDp(options: Bundle?): Pair<Int, Int> {
            val minW = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0
            val maxH = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0) ?: 0
            return (if (minW > 0) minW else 340) to (if (maxH > 0) maxH else 260)
        }

        /** How many dp the laid-out widget is taller than its size, or null if it can't be measured here. */
        private fun overflowDp(context: Context, v: RemoteViews, w: Int, h: Int): Float? = runCatching {
            // Themed like a launcher, not like the app: views without their own font then get the system default one.
            val ctx = themedMeasureContext(context)
            val d = ctx.resources.displayMetrics.density
            val root = v.apply(ctx, FrameLayout(ctx))
            root.measure(
                View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            )
            root.measuredHeight / d - h
        }.getOrNull()

        private fun render(prep: Prepared, now: LocalDateTime, elapsedNow: Long, slackDp: Int): RemoteViews {
            val ctx = prep.ctx
            val configured = prep.configured
            val snap = prep.snap
            val actual = prep.actual
            val heroStyle = prep.heroStyle
            val density = prep.density
            val widthDp = prep.widthDp
            val heightDp = prep.fullHeightDp - slackDp
            val v = RemoteViews(ctx.packageName, if (heroStyle) R.layout.widget_hero else R.layout.widget)
            val fit = WidgetFit.choose(
                heightDp, widthDp, prep.fontScale, prep.lineCounts, prep.alertLines, prep.rows.size, heroStyle,
                alertReplacesPill = !actual.offSchedule,
            )
            var showBadge = fit.badge
            var showRefresh = fit.refresh
            fun headerRoom() = widthDp - 44 - (if (showBadge) 46 else 0) - (if (showRefresh) 56 else 0)
            var statusSp = if (fit.hero) 30f else 22f
            val lastKnown = Facts.lastKnownLabel(ctx, actual)
            val statusText = ctx.getString(when {
                !configured -> R.string.power_setup
                actual.power == Power.ON -> R.string.power_on
                actual.power == Power.OFF -> R.string.power_off
                snap.warning == null -> R.string.power_unknown
                headerRoom() < 8 * statusSp * prep.fontScale -> R.string.status_short_unknown
                else -> R.string.unknown_state
            })
            var factLabel = lastKnown
            if (lastKnown != null) {
                // A warning is meaningful only if both the last-known value and the
                // current (schedule/DTEK) status remain legible. Badge is redundant.
                val metrics = ctx.resources.displayMetrics
                val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG)
                fun textDp(text: String, sp: Float, status: Boolean): Float {
                    paint.typeface = if (status) android.graphics.Typeface.create("google-sans", android.graphics.Typeface.NORMAL)
                        else android.graphics.Typeface.DEFAULT
                    paint.textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sp, metrics)
                    return paint.measureText(text) / density
                }
                fun fits(label: String) = textDp(statusText, statusSp, true) + textDp(label, 13f, false) + 10 <= headerRoom()
                val shortLabel = ctx.getString(if (actual.lastKnown == true) R.string.fact_last_on_short else R.string.fact_last_off_short)
                if (!fits(lastKnown)) showBadge = false
                if (!fits(lastKnown)) factLabel = shortLabel
                if (!fits(factLabel!!)) showRefresh = false
                while (!fits(factLabel!!) && statusSp > 16f) statusSp -= 1f
                if (fits(lastKnown)) factLabel = lastKnown
            }
            val headerWidth = headerRoom()
            v.setTextViewTextSize(R.id.status, TypedValue.COMPLEX_UNIT_SP, statusSp)
            v.setTextViewText(R.id.status, statusText)
            when {
                !configured -> {
                    v.setImageViewResource(R.id.badge, R.drawable.badge_unknown)
                }
                actual.power == Power.ON -> {
                    v.setImageViewResource(R.id.badge, R.drawable.badge_on)
                }
                actual.power == Power.OFF -> {
                    v.setImageViewResource(R.id.badge, R.drawable.badge_off)
                }
                else -> {
                    v.setImageViewResource(R.id.badge, R.drawable.badge_unknown)
                }
            }

            // Actual state from the address's SvitloBot channel, next to the scheduled one.
            val fact = prep.fact
            if (fact == null) {
                v.setViewVisibility(R.id.fact, View.GONE)
            } else {
                val current = Facts.fresh(fact, now.atZone(KYIV).toInstant().toEpochMilli()) != null
                // The status already follows a fresh fact: name the mismatch instead of a red warning.
                val mismatch = current && snap.power != Power.UNKNOWN && (snap.power == Power.ON) != fact.on && !actual.offSchedule
                val text = factLabel ?: if (actual.offSchedule) "· " + Facts.short(ctx, actual) else if (!current) ctx.getString(R.string.fact_unknown) else {
                    val dur = duration(ctx, kyivMillisBetween(fact.since!!, now).coerceAtLeast(0))
                    ctx.getString(if (fact.on == true) R.string.fact_on else R.string.fact_off, dur)
                }
                v.setTextViewText(R.id.fact, if (mismatch) "⚠ $text" else text)
                v.setContentDescription(R.id.fact, lastKnown)
                v.setTextColor(R.id.fact, ctx.getColor(if (mismatch) R.color.w_error else R.color.w_on_surface_variant))
                v.setViewVisibility(R.id.fact, View.VISIBLE)
            }

            val emergency = snap.emergency && configured
            val showAlert = emergency && fit.alert
            // Next change: a pill with a live countdown, or a plain line under the status when there's no room.
            val next = prep.next
            if (next != null) {
                val midnight = next.toLocalDate() != now.toLocalDate() && next.hour == 0 && next.minute == 0
                val tomorrow = next.toLocalDate() != now.toLocalDate() && !midnight
                val time = if (midnight) "24:00" else formatHm(next.hour, next.minute)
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
                v.setTextViewText(R.id.subtitle, if (fit.pill) prep.subtitle else ctx.getString(plain, time))
            } else {
                v.setViewVisibility(R.id.countdown, View.GONE)
                // Off schedule: "should be off until 18:00" instead of a countdown.
                val form = if (fit.short && !heroStyle) Facts.Form.SHORT else Facts.formFor(widthDp - 40)
                val pillText = Facts.note(ctx, actual, snap.nextChange, now, form) ?: ctx.getString(prep.idle)
                v.setTextViewText(R.id.next_label, pillText)
                val subtitle = if (fit.pill || !configured || showAlert) prep.subtitle
                    else Facts.note(ctx, actual, snap.nextChange, now, Facts.formFor(widthDp - 120)) ?: ctx.getString(prep.idle)
                v.setTextViewText(R.id.subtitle, subtitle)
            }
            v.setViewVisibility(R.id.pill, if (fit.pill) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.refresh, if (showRefresh) View.VISIBLE else View.GONE)
            v.setViewVisibility(R.id.badge, if (showBadge) View.VISIBLE else View.GONE)
            val pillSp = if (fit.hero && !heroStyle) 16 else 14
            if (!heroStyle) v.setTextViewTextSize(R.id.countdown, TypedValue.COMPLEX_UNIT_SP, pillSp.toFloat())
            // Texts from the layout XML would be resolved by the launcher in the system language, not the app's.
            v.setTextViewText(R.id.alert, ctx.getString(R.string.emergency_banner))
            v.setTextViewText(R.id.upcoming_title, ctx.getString(R.string.upcoming_title))
            v.setViewVisibility(R.id.alert, if (showAlert) View.VISIBLE else View.GONE)
            val compactWarning = emergency && !showAlert
            val inPill = fit.pill && !actual.offSchedule
            v.fitEmergency(ctx, R.id.subtitle, compactWarning && !inPill, headerWidth, 13)
            v.fitEmergency(ctx, R.id.next_label, compactWarning && inPill, widthDp - 60, pillSp)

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

            v.setTextViewText(R.id.intervals, when (fit.lines) {
                0 -> ""
                1 -> prep.lines.firstOrNull().orEmpty()
                else -> prep.lines.take(fit.lines).joinToString("\n")
            })
            v.setViewVisibility(R.id.intervals, if (fit.lines == 0 || !configured) View.GONE else View.VISIBLE)

            // Tall widgets: the upcoming outages as a list instead of empty space.
            v.removeAllViews(R.id.upcoming)
            val listCount = minOf(fit.list, prep.rows.size)
            for (ri in 0 until listCount) {
                val r = prep.rows[ri]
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

            v.setInt(android.R.id.background, "setBackgroundResource", if (Glass.enabled(ctx)) R.drawable.glass_surface else R.drawable.widget_bg)
            // android.R.id.background lets Android 12+ animate the app opening out of the widget.
            v.setOnClickPendingIntent(android.R.id.background, prep.openPi)
            v.setOnClickPendingIntent(R.id.refresh, prep.refreshPi)
            return v
        }

        class Row(val day: String, val time: String, val duration: String, val outage: Boolean)

        /** Outages still ahead (or going on), then a line about tomorrow if its schedule isn't known. */
        fun upcomingRows(ctx: Context, snap: Snapshot, now: LocalDateTime): List<Row> {
            val today = now.toLocalDate()
            val ahead = Logic.intervals(listOfNotNull(snap.today, snap.tomorrow)).filter { it.end.isAfter(now) }
            val rows = mutableListOf<Row>()
            if (snap.warning == null && snap.today != null && ahead.none { it.start.toLocalDate() == today }) {
                rows += Row(ctx.getString(R.string.today), ctx.getString(R.string.row_no_more), "", false)
            }
            ahead.forEach { iv ->
                val day = iv.start.toLocalDate()
                val label = when {
                    snap.warning == null && !iv.start.isAfter(now) -> ctx.getString(R.string.now_label)
                    day == today -> ctx.getString(R.string.today)
                    else -> ctx.getString(R.string.tomorrow)
                }
                rows += if (iv.open) Row(label, ctx.getString(R.string.span_open, Logic.hm(iv.start, day)), "", true)
                else Row(label, "${Logic.hm(iv.start, day)}–${Logic.hm(iv.end, day)}", duration(ctx, kyivMillisBetween(iv.start, iv.end)), true)
            }
            when {
                snap.tomorrow == null && snap.today != null -> rows += Row(ctx.getString(R.string.tomorrow), ctx.getString(R.string.no_schedule_yet), "", false)
                snap.warning == null && snap.tomorrow != null && snap.tomorrow.off.none { it } ->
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
    fun choose(
        heightDp: Int, widthDp: Int, fontScale: Float, lineCounts: List<Int>, alertLines: Int,
        listCount: Int = 0, heroPill: Boolean = false, alertReplacesPill: Boolean = true,
    ): Fit {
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
        val bannerOnly = alertReplacesPill && alertLines > 0 && top >= alertH
        fun Fit.header() = copy(short = short, refresh = refresh, badge = badge, pill = this.pill && !bannerOnly)

        if (!bannerOnly && top < pill) return Fit(1, false, false, 0, timeline = false, pill = false, alert = false).header()
        // A tiny widget swaps the emergency banner for a short note under the status.
        if (!bannerOnly && top < pill + alertH) return Fit(1, false, false, 0, timeline = false, alert = false).header()
        val room = top - (if (bannerOnly) 0f else pill) - alertH - TIMELINE_MARGIN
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
