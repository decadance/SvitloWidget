package app.svitlograf

import android.content.Context
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** How the actual state (SvitloBot) differs from the schedule right now. */
enum class Deviation {
    NONE,

    /** The schedule says off, SvitloBot says the power is on. */
    ON_UNPLANNED,

    /** The schedule says on, SvitloBot says the power is off. */
    OFF_UNPLANNED,
}

/**
 * The state every screen shows: the fresh SvitloBot fact wins over the schedule.
 * [scheduled] is what the schedule says, [power] what to show, [since] when the fact last changed (null if no fact).
 */
class Actual(val scheduled: Power, val power: Power, val deviation: Deviation, val since: LocalDateTime?) {
    val offSchedule: Boolean get() = deviation != Deviation.NONE
}

object Facts {
    /**
     * A fact older than this no longer overrides the schedule. Background syncs run every 15 min (Android's minimum),
     * often 20–30 min in doze, so a tighter limit would make the card flip between fact and schedule.
     */
    const val OVERRIDE_MS = 40 * 60_000L

    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    /** The fact's on/off if it is fresh enough to trust, else null (then only the schedule counts). */
    fun fresh(fact: Svitlobot.State?, nowMs: Long): Boolean? {
        val on = fact?.on ?: return null
        val age = nowMs - fact.checkedAt
        return if (fact.checkedAt > 0 && age in 0 until OVERRIDE_MS) on else null
    }

    fun resolve(scheduled: Power, fact: Svitlobot.State?, nowMs: Long): Actual {
        val on = fresh(fact, nowMs) ?: return Actual(scheduled, scheduled, Deviation.NONE, null)
        val deviation = when {
            on && scheduled == Power.OFF -> Deviation.ON_UNPLANNED
            !on && scheduled == Power.ON -> Deviation.OFF_UNPLANNED
            else -> Deviation.NONE
        }
        return Actual(scheduled, if (on) Power.ON else Power.OFF, deviation, fact?.since)
    }

    /** For an address: only a configured one (region and group known) uses its SvitloBot channel. */
    fun of(ctx: Context, place: Place?, scheduled: Power, configured: Boolean, nowMs: Long = System.currentTimeMillis()): Actual =
        resolve(scheduled, if (configured) Svitlobot.state(ctx, place?.channel) else null, nowMs)

    /** "21:00", "24:00" or "завтра 07:00". */
    fun time(ctx: Context, at: LocalDateTime, now: LocalDateTime): String {
        val midnight = at.toLocalDate() != now.toLocalDate() && at.hour == 0 && at.minute == 0
        return when {
            midnight -> "24:00"
            at.toLocalDate() != now.toLocalDate() -> ctx.getString(R.string.dev_tomorrow_fmt, at.format(hm))
            else -> at.format(hm)
        }
    }

    /**
     * The line that replaces the schedule countdown while the fact differs from it.
     * [scheduleNext] is when the schedule's current state ends (Snapshot.nextChange).
     */
    fun note(ctx: Context, a: Actual, scheduleNext: LocalDateTime?, now: LocalDateTime, short: Boolean = false): String? =
        note(ctx, a, scheduleNext, now, if (short) Form.SHORT else Form.FULL)

    /** FULL: "Не за графіком: мало бути вимкнено до 18:00"; MEDIUM: "мало бути вимкнено до 18:00" (next to the status); SHORT: "не за графіком". */
    enum class Form { FULL, MEDIUM, SHORT }

    /** The longest form that is likely to fit a line [widthDp] wide at ~13sp. */
    fun formFor(widthDp: Int) = when { widthDp >= 360 -> Form.FULL; widthDp >= 230 -> Form.MEDIUM; else -> Form.SHORT }

    fun note(ctx: Context, a: Actual, scheduleNext: LocalDateTime?, now: LocalDateTime, form: Form): String? {
        if (!a.offSchedule) return null
        if (form == Form.SHORT) return ctx.getString(R.string.dev_short)
        val until = scheduleNext?.let { time(ctx, it, now) }
        if (form == Form.MEDIUM && until != null)
            return ctx.getString(if (a.deviation == Deviation.ON_UNPLANNED) R.string.dev_on_mid else R.string.dev_off_mid, until)
        if (form == Form.MEDIUM) return ctx.getString(R.string.dev_short)
        return when (a.deviation) {
            Deviation.ON_UNPLANNED -> if (until != null) ctx.getString(R.string.dev_on_until, until) else ctx.getString(R.string.dev_on)
            Deviation.OFF_UNPLANNED -> if (until != null) ctx.getString(R.string.dev_off_until, until) else ctx.getString(R.string.dev_off)
            Deviation.NONE -> null
        }
    }
}
