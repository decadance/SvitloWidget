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
class Actual(
    val scheduled: Power, val power: Power, val deviation: Deviation, val since: LocalDateTime?,
    /** An unplanned DTEK outage at the exact address (emergency or repairs); overrides the schedule unless a fresh channel reports power. */
    val outage: Dtek.House? = null,
    /** Last reported channel state when the source cannot currently confirm it. */
    val lastKnown: Boolean? = null,
) {
    val offSchedule: Boolean get() = deviation != Deviation.NONE || outage != null
}

object Facts {
    /**
     * A fact older than this no longer overrides the schedule. Background syncs run every 15 min (Android's minimum),
     * often 20–30 min in doze, so a tighter limit would make the card flip between fact and schedule.
     */
    const val OVERRIDE_MS = 40 * 60_000L

    internal fun expiresAt(fact: Svitlobot.State): Long =
        if (fresh(fact, fact.checkedAt) != null) fact.checkedAt + OVERRIDE_MS else 0L

    private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.US)

    /** The fact's on/off if it is fresh enough to trust, else null (then only the schedule counts). */
    fun fresh(fact: Svitlobot.State?, nowMs: Long): Boolean? {
        val on = fact?.on ?: return null
        if (fact.error != null || fact.checkedAt <= 0 || nowMs - fact.checkedAt !in 0 until OVERRIDE_MS) return null
        val event = fact.since?.atZone(KYIV)?.toInstant()?.toEpochMilli() ?: return null
        return on.takeIf { event <= fact.checkedAt }
    }

    fun resolve(scheduled: Power, fact: Svitlobot.State?, nowMs: Long): Actual {
        val on = fresh(fact, nowMs) ?: return Actual(scheduled, scheduled, Deviation.NONE, null,
            lastKnown = fact?.takeIf { it.since != null }?.on)
        val deviation = when {
            on && scheduled == Power.OFF -> Deviation.ON_UNPLANNED
            !on && scheduled == Power.ON -> Deviation.OFF_UNPLANNED
            else -> Deviation.NONE
        }
        return Actual(scheduled, if (on) Power.ON else Power.OFF, deviation, fact?.since)
    }

    /** For an address: only a configured one (region and group known) uses its SvitloBot channel. */
    fun of(ctx: Context, place: Place?, scheduled: Power, configured: Boolean, nowMs: Long = System.currentTimeMillis()): Actual {
        val fact = if (configured) Svitlobot.state(ctx, place?.channel) else null
        return resolve(scheduled, fact, Dtek.active(ctx, place, nowMs), nowMs)
    }

    /** With a DTEK outage at the address: power off, unless a fresh SvitloBot fact says on (then the outage is only a note). */
    fun resolve(scheduled: Power, fact: Svitlobot.State?, outage: Dtek.House?, nowMs: Long): Actual {
        val base = resolve(scheduled, fact, nowMs)
        val h = outage ?: return base
        if (base.power == Power.ON && base.since != null && h.start != null && base.since.isAfter(h.start)) {
            return Actual(scheduled, Power.ON, base.deviation, base.since, h)
        }
        return Actual(scheduled, Power.OFF, if (scheduled == Power.ON) Deviation.OFF_UNPLANNED else Deviation.NONE, h.start, h, base.lastKnown)
    }

    fun lastKnownLabel(ctx: Context, a: Actual): String? =
        a.lastKnown?.let { ctx.getString(if (it) R.string.fact_last_on else R.string.fact_last_off) }

    /** "не за графіком", or "аварія" for a DTEK outage at the address. */
    fun short(ctx: Context, a: Actual): String = a.outage?.let {
        if (a.power == Power.ON) ctx.getString(R.string.dtek_short_but_on)
        else ctx.getString(if (it.emergency) R.string.dtek_short_emergency else R.string.dtek_short_other)
    } ?: ctx.getString(R.string.dev_short)

    /** "Аварійне відключення до 05:14" and its shorter forms. */
    private fun outageNote(ctx: Context, h: Dtek.House, now: LocalDateTime, form: Form): String {
        val until = h.end?.takeIf { it.isAfter(now) }?.let { time(ctx, it, now) }
        return when (form) {
            Form.SHORT -> ctx.getString(if (h.emergency) R.string.dtek_short_emergency else R.string.dtek_short_other)
            Form.MEDIUM -> if (until != null) ctx.getString(if (h.emergency) R.string.dtek_mid_emergency else R.string.dtek_mid_other, until)
                else ctx.getString(if (h.emergency) R.string.dtek_short_emergency else R.string.dtek_short_other)
            Form.FULL -> if (until != null) ctx.getString(if (h.emergency) R.string.dtek_full_emergency_until else R.string.dtek_full_other_until, until)
                else ctx.getString(if (h.emergency) R.string.dtek_full_emergency else R.string.dtek_full_other)
        }
    }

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
        a.outage?.let {
            if (a.power == Power.ON) return ctx.getString(if (form == Form.FULL) R.string.dtek_full_but_on else R.string.dtek_short_but_on)
            return outageNote(ctx, it, now, form)
        }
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

class ScheduleWarning(val emergency: Boolean, val updated: Long, private val disputed: Boolean = false) {
    val short = when {
        emergency -> R.string.warn_emergency
        disputed -> R.string.warn_disputed
        else -> R.string.warn_old
    }

    fun detail(ctx: Context) = when {
        emergency -> ctx.getString(R.string.emergency_banner)
        disputed -> ctx.getString(R.string.disputed_detail)
        else -> ctx.getString(R.string.warn_detail, kyivStamp(updated))
    }
}

internal fun Prefs.warning(region: RegionData?, group: String?): ScheduleWarning? {
    if (region == null || group == null || (!region.emergency && !isStale(region.id, group))) return null
    return ScheduleWarning(region.emergency, fetchedAt(region.id, group), disputed(region.id, group))
}

internal fun Prefs.displaySnapshot(region: RegionData?, group: String?, now: LocalDateTime): Snapshot {
    val snap = Snapshot.build(region, group, now)
    val warning = warning(region, group) ?: return snap
    return Snapshot(Power.UNKNOWN, null, snap.today, snap.tomorrow, snap.emergency, warning)
}
