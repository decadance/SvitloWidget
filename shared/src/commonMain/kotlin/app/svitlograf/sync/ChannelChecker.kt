package app.svitlograf.sync

import app.svitlograf.model.ChannelState
import app.svitlograf.model.GroupMatch
import app.svitlograf.model.Place
import app.svitlograf.schedule.ChannelParser
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException

/**
 * Reads a SvitloBot channel, works out its power state and which schedule group it follows, and
 * stores that. A failed read keeps the last known state and only notes the error.
 */
class ChannelChecker(
    private val prefs: PreferenceStorage,
    private val feedStorage: FeedStorage,
    private val fetcher: ChannelFetcher,
    private val clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) {
    /** Reads channel [name] and stores what it says; [place] is the address it is attached to. */
    suspend fun check(name: String, place: Place?): ChannelState {
        val state = when (val result = fetch(name)) {
            is ChannelFetcher.Result.Page -> read(name, result.html, place)
            is ChannelFetcher.Result.Failed -> prefs
                .channelState(name)
                ?.copy(error = result.error)
                ?: ChannelState.failed(name, result.error)
        }

        prefs.setChannelState(state)

        return state
    }

    /**
     * Called from the periodic sync: one request per distinct channel. A channel that fails
     * doesn't stop the others, and nothing is thrown, so widgets and alarms refresh regardless.
     */
    suspend fun checkAll() {
        val places = prefs.places

        places.mapNotNull { it.channel }.distinct().forEach { name ->
            check(name, places.firstOrNull { it.channel == name })
        }
    }

    /**
     * An optional feature must never break the sync or the app: whatever the fetcher throws
     * becomes a failed read. Cancellation is passed on.
     */
    private suspend fun fetch(name: String): ChannelFetcher.Result =
        runCatching { fetcher.fetch(name) }.getOrElse { error ->
            if (error is CancellationException) throw error

            ChannelFetcher.Result.Failed(error.message ?: error::class.simpleName.orEmpty())
        }

    private fun read(name: String, html: String, place: Place?): ChannelState {
        val page = ChannelParser.parse(name, html)

        if (page.events.isEmpty() && page.schedule.isEmpty()) {
            return ChannelState(
                name = name,
                title = page.title,
                checkedAt = clock(),
                on = null,
                since = null,
                region = null,
                group = null,
                candidates = emptyList(),
                error = ChannelState.NO_POSTS,
            )
        }

        val matches = feedStorage.load()?.let { GroupMatch.find(it, page.schedule) }.orEmpty()
        val match = GroupMatch.pick(matches, place)
        val last = page.lastEvent

        return ChannelState(
            name = name,
            title = page.title,
            checkedAt = clock(),
            on = last?.on,
            since = last?.at,
            region = match?.region,
            group = match?.group,
            candidates = matches,
            error = null,
        )
    }
}
