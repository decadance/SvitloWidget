package app.svitlograf.sync

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.GROUP
import app.svitlograf.ScheduleFixtures.REGION
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.TOMORROW
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.ChannelState
import app.svitlograf.model.Feed
import app.svitlograf.model.Region
import app.svitlograf.storage.PreferenceStorage
import com.russhwolf.settings.MapSettings
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ChannelAttacherTest {
    @Test fun attachesTheChannelToTheGivenPlace() {
        val work = prefs.addPlace("Work")
        fetcher.results += ChannelFetcher.Result.Page(page)

        val state = attach(CHANNEL, work.id)

        assertNotNull(state)
        assertEquals(true, state.on)
        assertEquals(CHANNEL, prefs.place(work.id)?.channel)
        assertNull(prefs.places.first { it.id != work.id }.channel)
        assertEquals(state, prefs.channelState(CHANNEL))
        assertEquals(listOf(CHANNEL), fetcher.fetched)
    }

    @Test fun anAddressWithoutAScheduleAdoptsTheChannelsOne() {
        val work = prefs.places.first()
        fetcher.results += ChannelFetcher.Result.Page(page)

        attach(CHANNEL, work.id)

        val adopted = assertNotNull(prefs.place(work.id))
        assertEquals(REGION, adopted.region)
        assertEquals(GROUP, adopted.group)
        assertEquals(CHANNEL, adopted.channel)
    }

    @Test fun adoptingTheScheduleTreatsItsDaysAsAlreadySeen() {
        val work = prefs.places.first()
        fetcher.results += ChannelFetcher.Result.Page(page)

        attach(CHANNEL, work.id)

        assertEquals(setOf(TODAY, TOMORROW), prefs.seen(REGION, GROUP)?.keys)
        assertEquals(false, prefs.emergencySeen(REGION))
    }

    @Test fun aConfiguredAddressKeepsItsGroup() {
        val home = prefs.places.first().copy(region = REGION, group = "1.1")
        prefs.updatePlace(home)
        fetcher.results += ChannelFetcher.Result.Page(page)

        val state = attach(CHANNEL, home.id)

        assertEquals(GROUP, state?.group)
        assertEquals("1.1", prefs.place(home.id)?.group)
        assertNull(prefs.seen(REGION, GROUP))
    }

    @Test fun aFailedReadKeepsTheChannelAndTheSchedule() {
        val work = prefs.places.first()
        fetcher.results += ChannelFetcher.Result.Failed("HTTP 404")

        val state = attach(CHANNEL, work.id)

        assertEquals("HTTP 404", state?.error)
        assertEquals(CHANNEL, prefs.place(work.id)?.channel)
        assertEquals(false, prefs.place(work.id)?.configured)
    }

    @Test fun anAddressThatIsGoneGetsNothing() {
        assertNull(attach(CHANNEL, placeId = 99))
        assertTrue(fetcher.fetched.isEmpty())
    }

    private val prefs = PreferenceStorage(MapSettings())
    private val fetcher = FakeChannelFetcher()
    private val feedStorage = ScheduleFixtures.storageWith(
        Feed(
            listOf(
                Region(
                    id = REGION,
                    nameUk = "Одеська область",
                    nameEn = "Odesa Oblast",
                    emergency = false,
                    groups = mapOf(
                        GROUP to listOf(day(TODAY, 28..35), day(TOMORROW, 12..19)),
                        "1.1" to listOf(day(TODAY, 0..5), day(TOMORROW, 0..5)),
                    ),
                ),
            ),
        ),
    )
    private val attacher = ChannelAttacher(
        prefs = prefs,
        feedStorage = feedStorage,
        channels = ChannelChecker(prefs, feedStorage, fetcher, clock = { CHECKED_AT }),
        today = { TODAY },
    )

    private fun attach(name: String, placeId: Int): ChannelState? {
        var outcome: Result<ChannelState?>? = null
        val block: suspend () -> ChannelState? = { attacher.attach(name, placeId) }

        // The fake fetcher never suspends, so the block finishes before startCoroutine returns.
        block.startCoroutine(Continuation(EmptyCoroutineContext) { outcome = it })

        return checkNotNull(outcome) { "the attach suspended" }.getOrThrow()
    }

    private class FakeChannelFetcher : ChannelFetcher {
        val results = ArrayDeque<ChannelFetcher.Result>()
        val fetched = mutableListOf<String>()

        override suspend fun fetch(name: String): ChannelFetcher.Result {
            fetched += name

            return results.removeFirst()
        }
    }

    private companion object {
        const val CHANNEL = "svitlobot_x"
        const val CHECKED_AT = 5_000L

        /**
         * A SvitloBot page: the power came back at 08:30 on 4 November, and the schedule post is
         * group 2.1's, which the test feed has too.
         */
        val page = listOf(
            "<meta property=\"og:title\" content=\"SvitloBot test\">",
            "<div data-post=\"svitlobot_x/10\">",
            "<div class=\"tgme_widget_message_text\">Розклад:" +
                "<br>на сьогодні, 04.11.2026:<br>▪️14:00 - 18:00" +
                "<br>на завтра, 05.11.2026:<br>▪️06:00 - 10:00</div>",
            "<time datetime=\"2026-11-04T06:00:00Z\"></time>",
            "</div>",
            "<div data-post=\"svitlobot_x/11\">",
            "<div class=\"tgme_widget_message_text\">🟢 08:30 Світло з'явилося</div>",
            "<time datetime=\"2026-11-04T06:31:00Z\"></time>",
            "</div>",
        ).joinToString("\n")
    }
}
