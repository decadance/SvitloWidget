package app.svitlograf.storage

import app.svitlograf.model.Feed
import app.svitlograf.schedule.FeedParser
import kotlin.concurrent.Volatile

/** The last good feed, kept on disk with an in-memory parse cache. */
class FeedStorage(private val file: FeedFile) {
    companion object {
        /** Process-wide, so every instance shares one parse. */
        @Volatile
        private var cache: CachedFeed? = null
    }

    fun load(): Feed? = runCatching {
        if (!file.exists()) return null

        val stamp = file.stamp()
        cache?.takeIf { it.stamp == stamp }?.feed
            ?: FeedParser.parse(file.read()).also { cache = CachedFeed(stamp, it) }
    }.getOrNull()

    /** Writes the raw feed atomically and caches its parsed form. */
    fun save(body: String, feed: Feed) {
        file.write(body)

        cache = CachedFeed(file.stamp(), feed)
    }

    fun exists(): Boolean = file.exists()

    private class CachedFeed(val stamp: Long, val feed: Feed)
}
