package app.svitlograf.sync

/** Downloads a public channel's web preview: its ~20 latest posts. */
interface ChannelFetcher {
    companion object {
        /** The channel's web preview page. */
        fun pageUrl(name: String) = "https://t.me/s/$name"
    }

    sealed class Result {
        class Page(val html: String) : Result()
        class Failed(val error: String) : Result()
    }

    /** Network errors come back as [Result.Failed]; this doesn't throw them. */
    suspend fun fetch(name: String): Result
}
