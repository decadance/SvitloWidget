package app.svitlograf.ui.preview

import app.svitlograf.model.ChannelState
import app.svitlograf.model.GroupMatch
import app.svitlograf.ui.component.ChannelSectionState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atTime
import kotlinx.datetime.minus

/** The SvitloBot segment's preview states, for the home address's channel. */
object ChannelSectionFakes {
    /** No channel attached yet: the hint on how to pick one. */
    val notSet = ChannelSectionState.NONE

    /** A check is running. */
    val checking = section(PreviewFakes.channelState, checking = true)

    /** Power on since 12:01 and the bot follows the address's own schedule. */
    val onSameGroup = section(PreviewFakes.channelState)

    /** Power off since yesterday and the bot follows another group, after a failed check. */
    val offOtherGroup = section(
        PreviewFakes.channelState.copy(
            on = false,
            since = PreviewFakes.now.date
                .minus(1, DateTimeUnit.DAY)
                .atTime(hour = 21, minute = 30),
            group = "1.1",
            candidates = listOf(GroupMatch(region = "odeska-oblast", group = "1.1")),
            error = PreviewFakes.FETCH_ERROR,
        ),
    )

    /** The channel could not be read at all. */
    val failed = section(ChannelState.failed(PreviewFakes.CHANNEL, error = "HTTP 404"))

    private fun section(state: ChannelState, checking: Boolean = false) =
        ChannelSectionState.create(
            place = PreviewFakes.channelPlace,
            state = state,
            checking = checking,
            regions = PreviewFakes.regions,
            today = PreviewFakes.now.date,
        )
}
