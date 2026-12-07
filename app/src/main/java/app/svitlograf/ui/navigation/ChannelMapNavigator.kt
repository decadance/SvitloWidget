package app.svitlograf.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Opens the SvitloBot map over the settings and brings the picked channel back. The settings read
 * it from [channelLinks], together with the links shared to the app.
 */
class ChannelMapNavigator(
    private val backStack: MutableList<NavKey>,
    private val links: Channel<String>,
) {
    val channelLinks: Flow<String> = links.receiveAsFlow()

    fun open() {
        if (!isOpen) backStack.add(ChannelMapDestination)
    }

    fun close() {
        if (isOpen) backStack.removeAt(backStack.lastIndex)
    }

    /** The map's channel: passed on once, then the map closes; later taps are ignored. */
    fun pick(channel: String) {
        if (!isOpen) return

        links.trySend(channel)
        close()
    }

    private val isOpen: Boolean
        get() = backStack.lastOrNull() == ChannelMapDestination
}
