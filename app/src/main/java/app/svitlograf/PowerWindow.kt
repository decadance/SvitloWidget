package app.svitlograf

import android.content.Context
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.time.LocalDateTime

internal data class PowerWindow(val start: LocalDateTime, val end: LocalDateTime) {
    companion object {
        fun find(days: List<DaySlots>, now: LocalDateTime, minutes: Int): PowerWindow? {
            val earliest = now.truncatedTo(java.time.temporal.ChronoUnit.MINUTES).let { if (it < now) it.plusMinutes(1) else it }
            var run: PowerWindow? = null
            for (day in days) {
                val midnight = day.date.atStartOfDay()
                for ((a, b, off) in V2.runs(day)) {
                    if (off) continue
                    val from = maxOf(earliest, midnight.plusMinutes((a * 60).toLong()))
                    val to = midnight.plusMinutes((b * 60).toLong())
                    if (from >= to) continue
                    if (run?.end == from) run = PowerWindow(run.start, to)
                    else {
                        if (run != null && kyivMillisBetween(run.start, run.end) >= minutes * 60_000L) return run
                        run = PowerWindow(from, to)
                    }
                }
            }
            return run?.takeIf { kyivMillisBetween(it.start, it.end) >= minutes * 60_000L }
        }

        fun show(ctx: Context, days: List<DaySlots>, now: LocalDateTime, note: String?) {
            val pad = (24 * ctx.resources.displayMetrics.density).toInt()
            val content = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, pad / 2, pad, pad)
            }
            val choices = ChipGroup(ctx).apply { isSingleSelection = true; isSelectionRequired = true }
            val result = TextView(ctx).apply { textSize = 19f; setPadding(0, pad / 2, 0, pad / 2) }
            content.addView(choices)
            content.addView(result)
            content.addView(TextView(ctx).apply { text = listOfNotNull(ctx.getString(R.string.window_hint), note).joinToString("\n") })
            for (minutes in listOf(30, 60, 120, 180, 240)) {
                val chip = Chip(ctx).apply {
                    text = Widget.duration(ctx, minutes * 60_000L)
                    isCheckable = true
                    isCheckedIconVisible = true
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) {
                            val w = find(days, now, minutes)
                            result.text = if (w == null) ctx.getString(R.string.window_none) else {
                                val date = w.start.toLocalDate()
                                val end = if (w.end.toLocalDate() == date || w.end.toLocalTime() == java.time.LocalTime.MIDNIGHT)
                                    Logic.hm(w.end, date) else Facts.time(ctx, w.end, now)
                                Notifier.dayLabel(ctx, date, now.toLocalDate()) + "\n" +
                                    Logic.hm(w.start, date) + " – " + end + " · " +
                                    Widget.duration(ctx, kyivMillisBetween(w.start, w.end))
                            }
                        }
                    }
                }
                choices.addView(chip)
                if (minutes == 120) chip.isChecked = true
            }
            MaterialAlertDialogBuilder(ctx).setTitle(R.string.window_title)
                .setView(android.widget.ScrollView(ctx).apply { addView(content) })
                .setPositiveButton(android.R.string.ok, null).show()
        }
    }
}
