package app.svitlograf.ui.main

import app.svitlograf.apple.AppGroup
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

/**
 * Events Swift hands to the screen: channel links from the map, widget taps, refreshes and quick
 * actions. They wait until the screen collects them, so a cold launch from one works.
 */
class AppInbox {
    internal val channelLinks: Flow<String>
        get() = links.receiveAsFlow()

    internal val shortcuts: Flow<AppShortcut>
        get() = shortcutEvents.receiveAsFlow()

    internal var viewModel: MainViewModel? = null

    fun channelLink(text: String) {
        links.trySend(text)
    }

    /** Selects the address a notification or widget opened; unknown ones are ignored. */
    fun openPlace(placeId: Int) {
        if (AppGroup.prefs.place(placeId) == null) return

        viewModel?.selectPlace(placeId) ?: run { AppGroup.prefs.selectedPlace = placeId }
    }

    /** A Home Screen quick action, or an App Shortcut, that Refresh or opens the map. */
    fun shortcut(shortcut: AppShortcut) {
        shortcutEvents.trySend(shortcut)
    }

    fun refresh() {
        viewModel?.refresh()
    }

    private val links = Channel<String>(Channel.UNLIMITED)

    private val shortcutEvents = Channel<AppShortcut>(Channel.UNLIMITED)
}
