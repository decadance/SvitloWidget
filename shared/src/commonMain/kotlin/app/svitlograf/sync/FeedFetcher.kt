package app.svitlograf.sync

import app.svitlograf.model.Feed

/** Downloads the outage feed (conditional GET by ETag) and stores it. */
interface FeedFetcher {
    companion object {
        const val SOURCE_URL =
            "https://raw.githubusercontent.com/chaichuk/UA-power-outages-monitor/main" +
                "/artifacts/last-message.json"
    }

    sealed class Result {
        data object Unchanged : Result()
        class Updated(val feed: Feed) : Result()
        class Failed(val error: String) : Result()
    }

    /**
     * ~7 KB gzipped; the whole feed is kept so switching region needs no refetch.
     * Network and parse errors keep the last good feed and are shown as the last error.
     */
    suspend fun fetch(): Result
}
