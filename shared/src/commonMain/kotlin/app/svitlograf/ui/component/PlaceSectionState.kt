package app.svitlograf.ui.component

import app.svitlograf.model.Place
import app.svitlograf.model.Region

/** The selected [place] and what its fields can be set to. */
data class PlaceSectionState(
    val place: Place,
    /** Titles the section with the place's name instead of "Location" when there are several. */
    val showPlaceName: Boolean,
    /** All regions of the feed, unsorted. */
    val regions: List<Region>,
    /** The place's region, or null if it has none or the feed lacks it. */
    val region: Region?,
    val hasFeed: Boolean,
    /** The place's SvitloBot channel segment. */
    val channel: ChannelSectionState,
)
