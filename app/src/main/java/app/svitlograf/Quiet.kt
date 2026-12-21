package app.svitlograf

import android.app.TimePickerDialog
import android.content.Context
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import java.time.LocalTime
import java.util.Locale

internal data class Quiet(val enabled: Boolean, val start: Int, val end: Int, val allowed: Int) {
    fun blocks(kind: Int, now: LocalTime = LocalTime.now()): Boolean {
        if (!enabled || allowed and kind != 0) return false
        val minute = now.hour * 60 + now.minute
        return if (start < end) minute in start until end else minute >= start || minute < end
    }

    fun nextBoundary(now: java.time.ZonedDateTime): java.time.LocalDateTime? {
        if (!enabled || start == end || allowed and REMIND != 0) return null
        val minute = if (blocks(REMIND, now.toLocalTime())) end else start
        val today = now.toLocalDate().atTime(minute / 60, minute % 60).atZone(now.zone)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return next.withZoneSameInstant(KYIV).toLocalDateTime()
    }

    fun label(ctx: Context) = ctx.getString(R.string.quiet_title) +
        if (enabled) " · " + clock(start) + "–" + clock(end) else ""

    companion object {
        const val CHANGES = 1
        const val REMIND = 2
        const val FACT = 4
        const val EMERGENCY = 8

        private fun clock(m: Int) = String.format(Locale.US, "%02d:%02d", m / 60, m % 60)
        private fun prefs(ctx: Context) = ctx.getSharedPreferences(Prefs.NAME, Context.MODE_PRIVATE)
        fun read(ctx: Context) = with(prefs(ctx)) {
            Quiet(getBoolean("quiet", false), getInt("quiet_start", 1380),
                getInt("quiet_end", 420), getInt("quiet_allow", EMERGENCY))
        }

        fun edit(ctx: Context, saved: () -> Unit) {
            val q = read(ctx)
            val pad = (24 * ctx.resources.displayMetrics.density).toInt()
            val content = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(pad, 0, pad, pad / 2)
            }
            fun toggle(label: Int, checked: Boolean) = MaterialSwitch(ctx).apply {
                setText(label)
                isChecked = checked
                content.addView(this, -1, -2)
            }
            val enabled = toggle(R.string.quiet_enable, q.enabled)
            val times = intArrayOf(q.start, q.end)
            listOf(R.string.quiet_start, R.string.quiet_end).forEachIndexed { index, label ->
                val button = MaterialButton(ctx)
                fun update() { button.text = ctx.getString(label, clock(times[index])) }
                update()
                button.setOnClickListener {
                    val m = times[index]
                    TimePickerDialog(ctx, { _, h, min ->
                        times[index] = h * 60 + min
                        update()
                    }, m / 60, m % 60, true).show()
                }
                content.addView(button, -1, -2)
            }
            content.addView(TextView(ctx).apply { setText(R.string.quiet_allow) })
            val choices = mapOf(CHANGES to R.string.ch_changes, REMIND to R.string.quiet_remind,
                FACT to R.string.fact_channel, EMERGENCY to R.string.quiet_emergency)
                .mapValues { (key, label) -> toggle(label, q.allowed and key != 0) }
            MaterialAlertDialogBuilder(ctx).setTitle(R.string.quiet_title)
                .setView(ScrollView(ctx).apply { addView(content) })
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(android.R.string.ok) { _, _ ->
                    prefs(ctx).edit().putBoolean("quiet", enabled.isChecked)
                        .putInt("quiet_start", times[0]).putInt("quiet_end", times[1])
                        .putInt("quiet_allow", choices.filterValues { it.isChecked }.keys.sum()).apply()
                    saved()
                }.show()
        }
    }
}
