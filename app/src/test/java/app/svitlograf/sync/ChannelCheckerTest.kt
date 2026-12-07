package app.svitlograf.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.model.ChannelState
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChannelCheckerTest {
    @Before fun setup() {
        val sampleJson = javaClass.getResource("/sample.json")!!.readText()
        File(ctx.filesDir, "feed.json").writeText(sampleJson)

        prefs = PreferenceStorage(ctx)
        checker = ChannelChecker(prefs, FeedStorage(ctx), fetcher, clock = { 5_000L })
    }

    @Test fun storesWhatThePageSays() {
        fetcher.results += ChannelFetcher.Result.Page(fixture)

        val state = runBlocking { checker.check(CHANNEL, place = null) }

        assertEquals(true, state.on)
        assertEquals(LocalDateTime(2026, 12, 4, 15, 1), state.since)
        assertEquals("СвітлоБот ⚡ Desantniy_Bulvar", state.title)
        assertEquals(5_000L, state.checkedAt)
        assertNull(state.error)
        assertEquals(state, prefs.channelState(CHANNEL))
    }

    @Test fun failedCheckKeepsLastState() {
        fetcher.results += ChannelFetcher.Result.Page(fixture)
        val first = runBlocking { checker.check(CHANNEL, place = null) }
        fetcher.results += ChannelFetcher.Result.Failed("HTTP 404")

        val second = runBlocking { checker.check(CHANNEL, place = null) }

        assertEquals(first.on, second.on)
        assertEquals(first.since, second.since)
        assertEquals(first.title, second.title)
        assertEquals(first.checkedAt, second.checkedAt)
        assertEquals("HTTP 404", second.error)
        assertEquals(second, prefs.channelState(CHANNEL))
    }

    @Test fun failedFirstCheckIsRecorded() {
        fetcher.results += ChannelFetcher.Result.Failed("HTTP 404")

        val state = runBlocking { checker.check(CHANNEL, place = null) }

        assertEquals(0L, state.checkedAt)
        assertEquals(CHANNEL, state.title)
        assertEquals("HTTP 404", state.error)
        assertEquals(state, prefs.channelState(CHANNEL))
    }

    @Test fun pageWithoutPowerPostsIsNoPosts() {
        val html = """<meta property="og:title" content="Some channel"><html></html>"""
        fetcher.results += ChannelFetcher.Result.Page(html)

        val state = runBlocking { checker.check(CHANNEL, place = null) }

        assertEquals(ChannelState.NO_POSTS, state.error)
        assertEquals("Some channel", state.title)
        assertNull(state.on)
    }

    @Test fun throwingFetcherIsAFailedReadAndOthersStillRun() {
        val first = prefs.places.first()
        prefs.updatePlace(first.copy(channel = CHANNEL))
        prefs.updatePlace(prefs.addPlace("B").copy(channel = "svitlobot_other"))
        fetcher.failure = IllegalStateException("bad header")
        fetcher.failOnly = CHANNEL
        fetcher.results += ChannelFetcher.Result.Page(fixture)

        runBlocking { checker.checkAll() }

        assertEquals("bad header", prefs.channelState(CHANNEL)?.error)
        assertNull(prefs.channelState("svitlobot_other")?.error)
        assertEquals(listOf(CHANNEL, "svitlobot_other"), fetcher.fetched)
    }

    @Test fun checkAllReadsEachChannelOnce() {
        val first = prefs.places.first()
        prefs.updatePlace(first.copy(channel = CHANNEL))
        val second = prefs.addPlace("B")
        prefs.updatePlace(second.copy(channel = CHANNEL))
        val third = prefs.addPlace("C")
        prefs.updatePlace(third.copy(channel = "svitlobot_other"))
        prefs.addPlace("D")
        repeat(2) { fetcher.results += ChannelFetcher.Result.Page(fixture) }

        runBlocking { checker.checkAll() }

        assertEquals(listOf(CHANNEL, "svitlobot_other"), fetcher.fetched)
        assertNotNull(prefs.channelState("svitlobot_other"))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val fixture = javaClass.getResource("/svitlobot_channel.html")!!.readText()
    private val fetcher = FakeChannelFetcher()
    private lateinit var prefs: PreferenceStorage
    private lateinit var checker: ChannelChecker

    private class FakeChannelFetcher : ChannelFetcher {
        val results = ArrayDeque<ChannelFetcher.Result>()
        val fetched = mutableListOf<String>()
        var failure: RuntimeException? = null
        var failOnly: String? = null

        override suspend fun fetch(name: String): ChannelFetcher.Result {
            fetched += name
            failure?.let { error -> if (failOnly == name) throw error }

            return results.removeFirst()
        }
    }

    private companion object {
        const val CHANNEL = "svitlobot_DesantniyBylv"
    }
}
