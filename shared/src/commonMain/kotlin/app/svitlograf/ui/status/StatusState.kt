package app.svitlograf.ui.status

import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Interval
import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.Region
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleFormatter
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.component.WidgetPreviewState
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

/**
 * Finished data for the native status views (the app card, the widget, later the watch) at one
 * moment. It holds no texts: the platform picks and formats the words.
 */
data class StatusState(
    /** The moment it describes, epoch ms; a widget timeline entry's date. */
    val atMs: Long,
    val placeId: Int,
    val title: Title,
    /** Kyiv time of the last fetch ("14:26"), stale after an hour; null: never or no data. */
    val updated: Updated?,
    val configured: Boolean,
    val power: Power,
    val nextSwitch: NextSwitch?,
    /** Why there is no countdown; null when [nextSwitch] is set. */
    val idle: Idle?,
    val emergency: Boolean,
    val fact: Fact?,
    val days: List<DayLine>,
    val timeline: List<TimelineDay>,
    /** Minutes since Kyiv midnight at [atMs], for the timeline's "now" mark. */
    val nowMinute: Int,
    val upcoming: List<UpcomingItem>,
) {
    companion object {
        /** A fetch older than this is marked stale, milliseconds. */
        const val STALE_AFTER_MS = 60 * 60_000L

        /** The most rows the upcoming list holds. */
        const val MAX_UPCOMING = 9

        fun create(input: StatusInput): StatusState {
            val snapshot = PowerSnapshot.build(input.region, input.place?.group, input.now)
            val nextSwitch = nextSwitch(snapshot, input)
            val presentDays = presentDays(snapshot)

            return StatusState(
                atMs = input.atMs,
                placeId = input.place?.id ?: NO_PLACE,
                title = title(input),
                updated = updated(input),
                configured = input.configured,
                power = snapshot.power,
                nextSwitch = nextSwitch,
                idle = if (nextSwitch == null) idle(input, snapshot) else null,
                emergency = snapshot.emergency && input.configured,
                fact = fact(input, snapshot),
                days = presentDays.map { (day, slots) -> dayLine(day, slots) },
                timeline = presentDays.map { (day, slots) -> TimelineDay(day, slots.off.toList()) },
                nowMinute = input.now.hour * MINUTES_PER_HOUR + input.now.minute,
                upcoming = upcoming(snapshot, input.now),
            )
        }

        private const val NO_PLACE = 0
        private const val MINUTES_PER_HOUR = 60
        private const val MILLIS_PER_MINUTE = 60_000L

        private fun title(input: StatusInput): Title {
            val place = input.place

            return Title(
                placeName = place?.name.orEmpty(),
                group = place?.group,
                manyPlaces = place != null && input.manyPlaces,
            )
        }

        private fun updated(input: StatusInput): Updated? {
            if (input.fetchedAtMs == 0L) return null

            val fetched = ScheduleCalculator.fromEpochMillis(input.fetchedAtMs)

            return Updated(ScheduleFormatter.time(fetched, fetched.date), input.stale)
        }

        /** A switch at midnight still belongs to today ("at 24:00"); later ones say tomorrow. */
        private fun nextSwitch(snapshot: PowerSnapshot, input: StatusInput): NextSwitch? {
            val next = snapshot.nextChange ?: return null
            val now = input.now
            val otherDay = next.date != now.date
            val midnight = next.hour == 0 && next.minute == 0
            val days = input.region?.days(input.place?.group.orEmpty()).orEmpty()
            val since = ScheduleCalculator.stateStart(snapshot, days, now) ?: now.date.atTime(0, 0)

            return NextSwitch(
                atMs = ScheduleCalculator.epochMillis(next),
                sinceMs = ScheduleCalculator.epochMillis(since),
                time = ScheduleFormatter.time(next, now.date),
                tomorrow = otherDay && !midnight,
                powerReturns = snapshot.power == Power.OFF,
            )
        }

        private fun idle(input: StatusInput, snapshot: PowerSnapshot): Idle {
            val fresh = input.region != null && !input.stale
            val unknown = snapshot.power == Power.UNKNOWN

            return when {
                !input.configured -> Idle.SETUP
                unknown && fresh -> Idle.NOT_PUBLISHED
                unknown -> Idle.TAP_REFRESH
                snapshot.tomorrow == null && snapshot.power == Power.ON -> Idle.NO_MORE_TODAY
                snapshot.tomorrow == null -> Idle.UNTIL_EOD
                else -> Idle.NO_CHANGE
            }
        }

        private fun fact(input: StatusInput, snapshot: PowerSnapshot): Fact? {
            val channel = input.channel?.takeIf { input.configured } ?: return null
            val on = channel.on
            val since = channel.since

            if (!channel.isCurrent(input.atMs) || on == null || since == null) {
                return Fact(known = false, on = false, elapsedMinutes = 0, mismatch = false)
            }

            val elapsed = ScheduleCalculator.millisBetween(since, input.now).coerceAtLeast(0)
            val knownSchedule = snapshot.power != Power.UNKNOWN

            return Fact(
                known = true,
                on = on,
                elapsedMinutes = (elapsed / MILLIS_PER_MINUTE).toInt(),
                mismatch = knownSchedule && (snapshot.power == Power.ON) != on,
            )
        }

        private fun presentDays(snapshot: PowerSnapshot): List<Pair<Day, DaySlots>> =
            listOfNotNull(
                snapshot.today?.let { Day.TODAY to it },
                snapshot.tomorrow?.let { Day.TOMORROW to it },
            )

        private fun dayLine(day: Day, slots: DaySlots): DayLine {
            val withPower = slots.off.count { off -> !off }
            val hasOutages = withPower < DaySlots.SLOTS

            return DayLine(
                day = day,
                outages = ScheduleFormatter.formatDay(slots),
                powerMinutes = if (hasOutages) withPower * DaySlots.SLOT_MINUTES else null,
            )
        }

        /**
         * Outages still ahead (or going on), then a note about tomorrow if its schedule isn't
         * known or has no outages.
         */
        private fun upcoming(snapshot: PowerSnapshot, now: LocalDateTime): List<UpcomingItem> {
            val ahead = ScheduleCalculator
                .intervals(listOfNotNull(snapshot.today, snapshot.tomorrow))
                .filter { it.end > now }
            val noMoreToday = snapshot.today != null && ahead.none { it.start.date == now.date }

            val items = buildList {
                if (noMoreToday) add(note(UpcomingLabel.TODAY, UpcomingNote.NO_MORE))
                ahead.forEach { add(outageItem(it, now)) }
                tomorrowNote(snapshot)?.let { add(note(UpcomingLabel.TOMORROW, it)) }
            }

            return items.take(MAX_UPCOMING)
        }

        private fun outageItem(outage: Interval, now: LocalDateTime): UpcomingItem {
            val day = outage.start.date
            val label = when {
                outage.start <= now -> UpcomingLabel.NOW
                day == now.date -> UpcomingLabel.TODAY
                else -> UpcomingLabel.TOMORROW
            }
            val start = ScheduleFormatter.time(outage.start, day)
            val end = ScheduleFormatter.time(outage.end, day)
            val millis = ScheduleCalculator.millisBetween(outage.start, outage.end)

            return UpcomingItem(
                label = label,
                time = "$start–$end",
                note = null,
                durationMinutes = (millis / MILLIS_PER_MINUTE).toInt(),
            )
        }

        private fun tomorrowNote(snapshot: PowerSnapshot): UpcomingNote? {
            val tomorrow = snapshot.tomorrow

            return when {
                tomorrow == null && snapshot.today != null -> UpcomingNote.NO_SCHEDULE_YET
                tomorrow != null && ScheduleCalculator.intervals(listOf(tomorrow)).isEmpty() ->
                    UpcomingNote.NO_OUTAGES
                else -> null
            }
        }

        private fun note(label: UpcomingLabel, note: UpcomingNote) =
            UpcomingItem(label, time = null, note = note, durationMinutes = null)
    }

    /** What the header names: with several addresses, the one shown. */
    data class Title(val placeName: String, val group: String?, val manyPlaces: Boolean)

    data class Updated(val time: String, val stale: Boolean)

    /** The next on/off switch; [time] is "24:00" for one at midnight. */
    data class NextSwitch(
        val atMs: Long,
        /**
         * When the current state began, epoch ms; midnight of today when the schedule doesn't
         * say.
         */
        val sinceMs: Long,
        val time: String,
        val tomorrow: Boolean,
        /** The switch brings the power back. */
        val powerReturns: Boolean,
    )

    /** Why there is no next switch to show, in the order the checks are made. */
    enum class Idle { SETUP, NOT_PUBLISHED, TAP_REFRESH, NO_MORE_TODAY, UNTIL_EOD, NO_CHANGE }

    /**
     * What the address's SvitloBot channel says: [known] is false when the last read is older than
     * an hour or has no power post; [mismatch] when it contradicts the schedule.
     */
    data class Fact(
        val known: Boolean,
        val on: Boolean,
        val elapsedMinutes: Int,
        val mismatch: Boolean,
    )

    /** A day's outages and the hours with power; [powerMinutes] only for a day with outages. */
    data class DayLine(val day: Day, val outages: String?, val powerMinutes: Int?)

    /** A day's half-hour slots, true where the power is off. */
    data class TimelineDay(val day: Day, val off: List<Boolean>)

    enum class Day { TODAY, TOMORROW }

    /** An outage row, or a note ([time] and [durationMinutes] are null) about a day. */
    data class UpcomingItem(
        val label: UpcomingLabel,
        val time: String?,
        val note: UpcomingNote?,
        val durationMinutes: Int?,
    )

    enum class UpcomingLabel { NOW, TODAY, TOMORROW }

    enum class UpcomingNote { NO_MORE, NO_SCHEDULE_YET, NO_OUTAGES }
}

/** What one [StatusState] is built from: the address, its region's schedule, and the clocks. */
class StatusInput(
    val place: Place?,
    /** The region of [place] from the saved feed; null before the first fetch. */
    val region: Region?,
    /** With several addresses the header names the one shown. */
    val manyPlaces: Boolean,
    /** When the feed was last fetched, epoch ms; 0 if never. */
    val fetchedAtMs: Long,
    /** The address's SvitloBot channel state; null without one. */
    val channel: ChannelState?,
    val now: LocalDateTime,
) {
    companion object {
        fun from(preview: WidgetPreviewState) = StatusInput(
            place = preview.place,
            region = preview.region,
            manyPlaces = preview.manyPlaces,
            fetchedAtMs = preview.fetchedAt,
            channel = preview.channel,
            now = preview.now,
        )

        /**
         * What the saved settings and feed say about [placeId]; zero or less means the selected
         * address, an unknown id the first one.
         */
        fun load(
            prefs: PreferenceStorage,
            feedStorage: FeedStorage,
            placeId: Int,
            now: LocalDateTime,
        ): StatusInput {
            val places = prefs.places
            val wanted = if (placeId <= 0) prefs.selectedPlace else placeId
            val place = places.firstOrNull { it.id == wanted } ?: places.first()

            return StatusInput(
                place = place,
                region = feedStorage.load()?.region(place.region),
                manyPlaces = places.size > 1,
                fetchedAtMs = prefs.fetchedAt,
                channel = place.channel?.let(prefs::channelState),
                now = now,
            )
        }
    }

    /** The moment [now] as epoch ms. */
    val atMs: Long get() = ScheduleCalculator.epochMillis(now)

    /** A schedule can be shown: the region is known and the address has a group. */
    val configured: Boolean get() = region != null && place?.group != null

    /** The last fetch is an hour old or more at [now]; never fetched counts as stale. */
    val stale: Boolean get() = atMs - fetchedAtMs >= StatusState.STALE_AFTER_MS

    /** The same input at another moment. */
    fun at(moment: LocalDateTime) = StatusInput(
        place = place,
        region = region,
        manyPlaces = manyPlaces,
        fetchedAtMs = fetchedAtMs,
        channel = channel,
        now = moment,
    )
}
