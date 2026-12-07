package app.svitlograf.ui.preview

import app.svitlograf.ui.component.PlaceSectionActions
import app.svitlograf.ui.component.PlaceSectionState

/** The place section's preview states and its no-op actions. */
object PlaceSectionFakes {
    val actions = object : PlaceSectionActions {}

    val configured = PlaceSectionState(
        place = PreviewFakes.channelPlace,
        showPlaceName = true,
        regions = PreviewFakes.regions,
        region = PreviewFakes.region,
        hasFeed = true,
        channel = ChannelSectionFakes.onSameGroup,
    )

    /** Before the first fetch: a new address, no regions to pick from. */
    val noFeed = PlaceSectionState(
        place = PreviewFakes.notSetPlace.copy(notifyBefore = false),
        showPlaceName = false,
        regions = emptyList(),
        region = null,
        hasFeed = false,
        channel = ChannelSectionFakes.notSet,
    )
}
