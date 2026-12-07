package app.svitlograf.apple

import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.ChannelAttacher
import app.svitlograf.sync.ChannelChecker
import app.svitlograf.sync.UrlSessionChannelFetcher

/**
 * Storage shared by the iOS app, its widget and its Share extension. One defaults instance per
 * process: settings listeners only hear changes made through the same instance.
 */
object AppGroup {
    const val ID = "group.app.svitlograf"

    val prefs: PreferenceStorage by lazy { PreferenceStorage(groupId = ID) }
    val feedStorage: FeedStorage by lazy { FeedStorage(groupId = ID) }
    val channelChecker: ChannelChecker by lazy {
        ChannelChecker(prefs, feedStorage, UrlSessionChannelFetcher())
    }
    val channelAttacher: ChannelAttacher by lazy {
        ChannelAttacher(prefs, feedStorage, channelChecker)
    }

    /** The language picked in the app: "uk", "en", or "" for the system one. */
    val languageTag: String
        get() = prefs.language
}
