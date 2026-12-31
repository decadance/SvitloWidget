package app.svitlograf.tv

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.LayoutInflater
import android.view.View
import android.widget.Chronometer
import android.widget.LinearLayout
import android.widget.TextView
import app.svitlograf.Deviation
import app.svitlograf.Facts
import app.svitlograf.KYIV
import app.svitlograf.Live
import app.svitlograf.Logic
import app.svitlograf.Place
import app.svitlograf.Power
import app.svitlograf.Prefs
import app.svitlograf.R
import app.svitlograf.Snapshot
import app.svitlograf.Store
import app.svitlograf.Svitlobot
import app.svitlograf.Widget
import app.svitlograf.kyivMillisBetween
import app.svitlograf.kyivStamp
import app.svitlograf.displaySnapshot
import com.google.android.material.card.MaterialCardView
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The 16:9 board shared by [TvActivity] and [TvDream]: one address as the hero on the left,
 * the other addresses and the hero's upcoming outages on the right.
 */
class TvBoard(private val root: View, private val interactive: Boolean) {
    private val ctx: Context = root.context
    private val sp = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
    private val handler = Handler(Looper.getMainLooper())
    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val inflater = LayoutInflater.from(ctx)

    private val updated: TextView = root.findViewById(R.id.tv_updated)
    private val body: View = root.findViewById(R.id.tv_body)
    private val empty: View = root.findViewById(R.id.tv_empty)
    private val alert: MaterialCardView = root.findViewById(R.id.tv_alert)
    private val alertText: TextView = root.findViewById(R.id.tv_alert_text)
    private val placesList: LinearLayout = root.findViewById(R.id.tv_places)
    private val upcoming: LinearLayout = root.findViewById(R.id.tv_upcoming)

    init {
        // Whole rows only: drop the ones that don't fit the card.
        // Global layout, not OnLayoutChange: the list keeps its bounds when bind() swaps the rows.
        // LinearLayout squeezes the last row into the space left instead of pushing it out,
        // so compare each row's natural height, not its laid-out bottom.
        upcoming.viewTreeObserver.addOnGlobalLayoutListener {
            val g = upcoming
            val anyWidth = View.MeasureSpec.makeMeasureSpec(g.width - g.paddingLeft - g.paddingRight, View.MeasureSpec.EXACTLY)
            val free = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
            for (i in 0 until g.childCount) {
                val c = g.getChildAt(i)
                if (c.visibility != View.VISIBLE) continue
                c.measure(anyWidth, free)
                if (c.top + c.measuredHeight > g.height - g.paddingBottom) c.visibility = View.GONE
            }
        }
    }

    /** Address shown as the hero; follows remote focus on the list. */
    private var heroId: Int = Prefs(ctx).selectedPlace

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        handler.removeCallbacks(rebind); handler.postDelayed(rebind, 300)
    }
    private val rebind = Runnable { bind() }
    private val tick = object : Runnable {
        override fun run() { bind(); handler.postDelayed(this, 30_000) }
    }

    fun start() {
        sp.registerOnSharedPreferenceChangeListener(listener)
        handler.removeCallbacks(tick)
        tick.run()
    }

    fun stop() {
        sp.unregisterOnSharedPreferenceChangeListener(listener)
        handler.removeCallbacksAndMessages(null)
    }

    /** Screensaver: move the hero to the next address. */
    fun next() {
        val ids = Prefs(ctx).places.filter { it.configured }.map { it.id }
        if (ids.size < 2) return
        heroId = ids[(ids.indexOf(heroId) + 1) % ids.size]
        bind()
    }

    fun bind() {
        val prefs = Prefs(ctx)
        val feed = Store.load(ctx)
        val now = LocalDateTime.now(KYIV)
        val places = prefs.places.filter { it.configured }

        // The oldest data on the board decides, so a region the source stopped publishing shows ⚠.
        val oldest = places.minByOrNull { prefs.fetchedAt(it.region, it.group) }
        val fetched = prefs.fetchedAt(oldest?.region, oldest?.group)
        updated.text = if (fetched == 0L) "" else
            ctx.getString(if (prefs.isStale(oldest?.region, oldest?.group)) R.string.tv_updated_stale else R.string.tv_updated, kyivStamp(fetched))

        body.visibility = if (places.isEmpty()) View.GONE else View.VISIBLE
        empty.visibility = if (places.isEmpty()) View.VISIBLE else View.GONE
        if (!interactive) empty.findViewById<View>(R.id.tv_empty_hint).visibility = View.GONE
        if (places.isEmpty()) return

        val hero = places.firstOrNull { it.id == heroId } ?: places.first().also { heroId = it.id }
        val snaps = places.associate { it.id to prefs.displaySnapshot(feed?.region(it.region), it.group, now) }
        hero(hero, snaps.getValue(hero.id), now, places.size > 1)
        list(places, snaps, now)
        upcoming(snaps.getValue(hero.id), now)

        // Soonest outage within the reminder window, across all addresses.
        val soon = places.mapNotNull { p ->
            val s = snaps.getValue(p.id)
            if (s.warning != null || actual(p, s).offSchedule) return@mapNotNull null
            val ivs = Logic.intervals(listOfNotNull(s.today, s.tomorrow))
            (Live.phase(ivs, now, prefs.minutesBefore) as? Live.Phase.Before)?.let { p to it.iv }
        }.minByOrNull { it.second.start }
        alert.visibility = if (soon == null) View.GONE else View.VISIBLE
        soon?.let { (p, iv) ->
            val mins = ((kyivMillisBetween(now, iv.start) + 59_999) / 60_000).toInt()
            val text = ctx.getString(R.string.tv_soon, mins, iv.start.format(hm))
            alertText.text = if (places.size > 1) ctx.getString(R.string.tv_soon_at, p.displayName(ctx), text) else text
        }
    }

    /** A fresh SvitloBot fact wins over the schedule. */
    private fun actual(p: Place, s: Snapshot) = Facts.of(ctx, p, s.power, s.today != null)

    private fun color(power: Power) = when (power) {
        Power.ON -> ctx.getColor(R.color.power_on)
        Power.OFF -> ctx.getColor(R.color.power_off)
        Power.UNKNOWN -> 0
    }

    private fun nextText(s: Snapshot, now: LocalDateTime): String? {
        val next = s.nextChange?.takeIf { s.power != Power.UNKNOWN } ?: return null
        val midnight = next.toLocalDate() != now.toLocalDate() && next.hour == 0 && next.minute == 0
        val tomorrow = next.toLocalDate() != now.toLocalDate() && !midnight
        val time = if (midnight) "24:00" else next.format(hm)
        val on = s.power == Power.ON
        return ctx.getString(
            when {
                on && !tomorrow -> R.string.next_off_at
                on -> R.string.next_off_at_tomorrow
                !tomorrow -> R.string.next_on_at
                else -> R.string.next_on_at_tomorrow
            }, time,
        )
    }

    private fun hero(p: Place, s: Snapshot, now: LocalDateTime, multi: Boolean) {
        root.findViewById<TextView>(R.id.tv_place).text =
            if (multi) ctx.getString(R.string.place_group_fmt, p.displayName(ctx), p.group) else ctx.getString(R.string.group_fmt, p.group)
        val a = actual(p, s)
        root.findViewById<TextView>(R.id.tv_status).setText(
            when (a.power) { Power.ON -> R.string.power_on; Power.OFF -> R.string.power_off; Power.UNKNOWN -> if (s.warning != null) R.string.unknown_state else R.string.power_unknown },
        )
        val dot = root.findViewById<View>(R.id.tv_dot)
        val c = color(a.power)
        dot.visibility = if (c == 0) View.INVISIBLE else View.VISIBLE
        if (c != 0) dot.background.mutate().setTint(c)

        val label = root.findViewById<TextView>(R.id.tv_next_label)
        val chrono = root.findViewById<Chronometer>(R.id.tv_countdown)
        val next = nextText(s, now)
        if (s.warning != null) {
            chrono.stop()
            chrono.visibility = View.GONE
            label.text = s.warning.detail(ctx)
        } else if (a.offSchedule) {
            chrono.stop()
            chrono.visibility = View.GONE
            label.text = Facts.note(ctx, a, s.nextChange, now)
        } else if (next != null) {
            label.text = next
            chrono.base = SystemClock.elapsedRealtime() + kyivMillisBetween(now, s.nextChange!!)
            chrono.isCountDown = true
            chrono.visibility = View.VISIBLE
            chrono.start()
        } else {
            chrono.stop()
            chrono.visibility = View.GONE
            label.setText(if (s.today == null) R.string.not_published else if (s.tomorrow == null) R.string.until_eod else R.string.no_change)
        }

        val factView = root.findViewById<TextView>(R.id.tv_fact)
        val fact = Svitlobot.state(ctx, p.channel)
        if (fact == null) factView.visibility = View.INVISIBLE else {
            val current = Facts.fresh(fact, System.currentTimeMillis()) != null
            val mismatch = current && s.power != Power.UNKNOWN && (s.power == Power.ON) != fact.on
            val t = Facts.lastKnownLabel(ctx, a) ?: if (a.outage != null) Facts.short(ctx, a) else if (!current) ctx.getString(R.string.fact_unknown) else ctx.getString(
                if (fact.on == true) R.string.fact_on else R.string.fact_off,
                Widget.duration(ctx, kyivMillisBetween(fact.since!!, now).coerceAtLeast(0)),
            )
            factView.text = if (mismatch) ctx.getString(R.string.tv_fact_mismatch, t.removePrefix("· ")) else t.removePrefix("· ")
            factView.setTextColor(
                if (mismatch) ctx.getColor(R.color.power_off)
                else com.google.android.material.color.MaterialColors.getColor(factView, com.google.android.material.R.attr.colorOnSurfaceVariant),
            )
            factView.visibility = View.VISIBLE
        }

        root.findViewById<TimelineView>(R.id.tv_timeline).set(s.today, s.tomorrow, now)
    }

    private fun list(places: List<Place>, snaps: Map<Int, Snapshot>, now: LocalDateTime) {
        if (places.size < 2) { placesList.removeAllViews(); return }
        // Rows are updated in place, so the remote focus never jumps while the board refreshes.
        val ids = places.map { it.id }
        val same = placesList.childCount == ids.size && ids.indices.all { placesList.getChildAt(it).tag == ids[it] }
        if (!same) {
            placesList.removeAllViews()
            places.forEach { p ->
                val row = inflater.inflate(R.layout.tv_place_row, placesList, false)
                row.tag = p.id
                row.id = View.generateViewId()
                row.nextFocusLeftId = row.id
                row.isFocusable = interactive
                // Moving through the list switches the hero, so the remote is all it takes.
                row.setOnFocusChangeListener { _, has -> if (has && heroId != p.id) { heroId = p.id; bind() } }
                placesList.addView(row)
            }
        }
        places.forEachIndexed { i, p ->
            val s = snaps.getValue(p.id)
            val row = placesList.getChildAt(i)
            row.isActivated = p.id == heroId
            row.findViewById<TextView>(R.id.tv_prow_name).text = p.displayName(ctx)
            val a = actual(p, s)
            row.findViewById<TextView>(R.id.tv_prow_next).text = s.warning?.let { ctx.getString(it.short) } ?: when (a.deviation) {
                Deviation.ON_UNPLANNED -> ctx.getString(R.string.dev_live_on)
                Deviation.OFF_UNPLANNED -> ctx.getString(R.string.dev_live_off)
                Deviation.NONE -> nextText(s, now) ?: ctx.getString(
                    when (s.power) { Power.ON -> R.string.power_on; Power.OFF -> R.string.power_off; Power.UNKNOWN -> if (s.warning != null) R.string.unknown_state else R.string.power_unknown },
                )
            }
            val dot = row.findViewById<View>(R.id.tv_prow_dot)
            val c = color(a.power)
            dot.visibility = if (c == 0) View.INVISIBLE else View.VISIBLE
            if (c != 0) dot.background.mutate().setTint(c)
        }
    }

    private fun upcoming(s: Snapshot, now: LocalDateTime) {
        upcoming.removeAllViews()
        Widget.upcomingRows(ctx, s, now).forEach { r ->
            val row = inflater.inflate(R.layout.tv_row, upcoming, false)
            row.findViewById<TextView>(R.id.tv_row_time).text = r.time
            row.findViewById<TextView>(R.id.tv_row_day).text =
                if (r.duration.isEmpty()) r.day else ctx.getString(R.string.tv_day_length, r.day, r.duration)
            row.findViewById<View>(R.id.tv_row_dot).visibility = if (r.outage) View.VISIBLE else View.INVISIBLE
            upcoming.addView(row)
        }
    }
}
