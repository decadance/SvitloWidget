package app.svitlograf.sync

import app.svitlograf.model.ChannelState
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import kotlinx.datetime.LocalDate

/**
 * Attaches a SvitloBot channel to an address outside the app (the iOS Share extension): stores
 * it, reads it, and lets an address without a schedule adopt the channel's, as the app does.
 */
class ChannelAttacher(
    private val prefs: PreferenceStorage,
    private val feedStorage: FeedStorage,
    private val channels: ChannelChecker,
    private val today: () -> LocalDate = { ScheduleCalculator.now().date },
) {
    /** Null when there is no address [placeId]; otherwise what the channel's first read found. */
    suspend fun attach(name: String, placeId: Int): ChannelState? {
        val place = prefs.place(placeId) ?: return null
        val withChannel = place.copy(channel = name)

        prefs.updatePlace(withChannel)
        val state = channels.check(name, withChannel)

        adoptSchedule(name, placeId, state)

        return state
    }

    /**
     * An address without a schedule yet takes the one its channel follows, but only while it still
     * has that channel.
     */
    private fun adoptSchedule(name: String, placeId: Int, state: ChannelState) {
        val match = state.match ?: return
        val place = prefs.place(placeId) ?: return
        if (place.configured || place.channel != name) return

        val adopted = place.copy(region = match.region, group = match.group)

        prefs.updatePlace(adopted)
        prefs.reseed(adopted, feedStorage.load(), today())
    }
}
