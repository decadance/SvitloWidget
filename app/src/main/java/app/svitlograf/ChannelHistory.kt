package app.svitlograf

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.content.res.AppCompatResources
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.Instant
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Keep isolated events as points when their duration is unknown. */
internal object ChannelHistory {
    data class Entry(val on: Boolean, val at: LocalDateTime, val end: LocalDateTime? = null)

    fun entries(state: Svitlobot.State, now: LocalDateTime): List<Entry> {
        val start = now.toLocalDate().atStartOfDay()
        val events = state.history
        val result = mutableListOf<Entry>()
        for ((i, e) in events.withIndex()) {
            val next = events.getOrNull(i + 1)
            if (next?.at == e.at && next.on == e.on) continue
            val end = next?.takeIf { it.at <= now && it.closes(e) }?.at
            if (e.at <= now && (e.at >= start || (end != null && end > start))) {
                result += Entry(e.on, e.at, end)
            }
        }
        // A pre-upgrade cache can report the current switch without a post ID.
        val since = state.since
        if (since != null && state.on != null && since <= now && result.lastOrNull()?.at != since) {
            result += Entry(state.on, since)
        }
        return result
    }

    fun bands(state: Svitlobot.State, now: LocalDateTime, nowMs: Long): List<DayScheduleView.Fact> {
        val start = now.toLocalDate().atStartOfDay()
        val checked = LocalDateTime.ofInstant(Instant.ofEpochMilli(state.checkedAt), KYIV)
        val fresh = Facts.fresh(state, nowMs)
        return entries(state, now).mapNotNull { e ->
            // Never project the latest report past the last successful read.
            val until = e.end ?: if (e.at == state.since && e.on == fresh) minOf(now, checked) else e.at
            if (until < start || until < e.at) return@mapNotNull null
            DayScheduleView.Fact(V2.nowHours(maxOf(e.at, start)), V2.nowHours(until), !e.on)
        }
    }

    private val time = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
    private val dated = DateTimeFormatter.ofPattern("dd.MM HH:mm", Locale.US)

    fun show(ctx: Context, state: Svitlobot.State, now: LocalDateTime) {
        val gap = (8 * ctx.resources.displayMetrics.density).toInt()
        val list = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(3 * gap, gap, 3 * gap, gap)
        }
        fun caption(message: String) = list.addView(TextView(ctx).apply {
            text = message
            setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyMedium)
            setPadding(0, gap, 0, gap)
        })
        val checked = ctx.getString(R.string.sb_checked, kyivStamp(state.checkedAt))
        caption(if (Facts.fresh(state, System.currentTimeMillis()) == null)
            ctx.getString(R.string.sb_history_stale, checked) else checked)
        for (e in entries(state, now).asReversed()) {
            val stamp = e.at.format(if (e.at.toLocalDate() == now.toLocalDate()) time else dated)
            val title = if (e.end == null)
                ctx.getString(if (e.on) R.string.fact_returned else R.string.fact_lost, stamp)
                else ctx.getString(if (e.on) R.string.sb_history_on else R.string.sb_history_off,
                    Widget.duration(ctx, kyivMillisBetween(e.at, e.end)))
            val fg = ctx.getColor(if (e.on) R.color.power_on_on_container else R.color.power_off_on_container)
            val bg = ctx.getColor(if (e.on) R.color.power_on_container else R.color.power_off_container)
            val row = TextView(ctx).apply {
                setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)
                text = if (e.end == null) title else title + "\n" + stamp + " – " + e.end.format(time)
                setTextColor(fg)
                setPadding(2 * gap, gap + gap / 2, 2 * gap, gap + gap / 2)
                background = GradientDrawable().apply { setColor(bg); cornerRadius = 2f * gap }
                val icon = AppCompatResources.getDrawable(ctx,
                    if (e.on) R.drawable.ic_v2_bolt else R.drawable.ic_v2_bolt_off)?.mutate()
                icon?.setTint(fg)
                setCompoundDrawablesRelativeWithIntrinsicBounds(icon, null, null, null)
                compoundDrawablePadding = gap
            }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = gap })
        }
        caption(ctx.getString(R.string.sb_history_hint))
        MaterialAlertDialogBuilder(ctx).setTitle(R.string.sb_history)
            .setView(ScrollView(ctx).apply { addView(list) })
            .setPositiveButton(android.R.string.ok, null).show()
    }
}
