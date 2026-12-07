package app.svitlograf.ui.component

import app.svitlograf.model.ChannelLink
import app.svitlograf.model.ChannelState
import app.svitlograf.model.GroupMatch
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.schedule.ScheduleFormatter
import kotlinx.datetime.LocalDate

/** The SvitloBot segment of the selected address's settings. */
data class ChannelSectionState(
    /** "t.me/<name>", or empty without a channel. */
    val link: String,
    /** The address has a channel: "Remove" is offered. */
    val canRemove: Boolean,
    val status: ChannelStatus,
) {
    companion object {
        val NONE = ChannelSectionState(link = "", canRemove = false, status = ChannelStatus.NotSet)

        /** At most this many groups are named when the channel's schedule fits several. */
        private const val MAX_LISTED_GROUPS = 4

        /**
         * The segment for [place]; [state] is the last check of its channel (null: not read yet),
         * [checking] a check that is running now.
         */
        fun create(
            place: Place,
            state: ChannelState?,
            checking: Boolean,
            regions: List<Region>,
            today: LocalDate,
        ): ChannelSectionState {
            val channel = place.channel ?: return NONE

            return ChannelSectionState(
                link = ChannelLink.short(channel),
                canRemove = true,
                status = status(place, state, checking, regions, today),
            )
        }

        private fun status(
            place: Place,
            state: ChannelState?,
            checking: Boolean,
            regions: List<Region>,
            today: LocalDate,
        ): ChannelStatus = when {
            checking || state == null -> ChannelStatus.Checking
            state.checkedAt == 0L -> ChannelStatus.Failed(state.error.orEmpty())
            state.error == ChannelState.NO_POSTS -> ChannelStatus.NoPosts(state.title)
            else -> ChannelStatus.Known(
                title = state.title,
                lastSwitch = lastSwitch(state, today),
                schedule = schedule(place, state, regions),
                lastError = state.error,
            )
        }

        private fun lastSwitch(state: ChannelState, today: LocalDate): ChannelStatus.LastSwitch? {
            val on = state.on ?: return null
            val since = state.since ?: return null
            val text = if (since.date == today) {
                ScheduleFormatter.time(since, since.date)
            } else {
                ScheduleFormatter.dateTime(since)
            }

            return ChannelStatus.LastSwitch(on, text)
        }

        private fun schedule(
            place: Place,
            state: ChannelState,
            regions: List<Region>,
        ): ChannelStatus.Schedule {
            val match = state.match
            val sameGroup = match != null &&
                match.region == place.region &&
                match.group == place.group

            return when {
                match != null && sameGroup -> ChannelStatus.Schedule.Same(group(match, regions))
                match != null && place.configured ->
                    ChannelStatus.Schedule.Other(group(match, regions))
                match != null -> ChannelStatus.Schedule.Found(group(match, regions))
                state.candidates.size > 1 -> ChannelStatus.Schedule.Several(
                    state.candidates.take(MAX_LISTED_GROUPS).map { group(it, regions) },
                )
                else -> ChannelStatus.Schedule.Unknown
            }
        }

        private fun group(match: GroupMatch, regions: List<Region>) = ChannelGroup(
            region = regions.firstOrNull { it.id == match.region },
            regionId = match.region,
            group = match.group,
        )
    }
}
