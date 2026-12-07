package app.svitlograf.ui.component

import app.svitlograf.model.Region

/** What the SvitloBot segment says about the selected address's channel. */
sealed interface ChannelStatus {
    /** No channel yet: how to pick one. */
    data object NotSet : ChannelStatus

    /** A check is running, or the channel hasn't been read yet. */
    data object Checking : ChannelStatus

    /** The channel was never read; [reason] is why the last try failed ("HTTP 404"). */
    data class Failed(val reason: String) : ChannelStatus

    /** The channel [title] has no power posts or schedule yet. */
    data class NoPosts(val title: String) : ChannelStatus

    data class Known(
        val title: String,
        /** The last power post; null: none yet. */
        val lastSwitch: LastSwitch?,
        val schedule: Schedule,
        /** Why the last check failed, while an older read is shown. */
        val lastError: String?,
    ) : ChannelStatus

    /** Power [on] or off since [since]: "08:30" today, "04.12 15:01" on another day. */
    data class LastSwitch(val on: Boolean, val since: String)

    /** The channel's schedule against the address's. */
    sealed interface Schedule {
        data class Same(val group: ChannelGroup) : Schedule

        data class Other(val group: ChannelGroup) : Schedule

        /** The address has no schedule yet. */
        data class Found(val group: ChannelGroup) : Schedule

        data class Several(val groups: List<ChannelGroup>) : Schedule

        data object Unknown : Schedule
    }
}

/** A group as the segment names it: the region's name in the app language, or its id. */
data class ChannelGroup(val region: Region?, val regionId: String, val group: String) {
    fun regionName(language: String): String = region?.name(language) ?: regionId
}
