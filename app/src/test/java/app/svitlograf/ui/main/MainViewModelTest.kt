package app.svitlograf.ui.main

import android.app.Application
import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.ChannelChecker
import app.svitlograf.sync.ChannelFetcher
import app.svitlograf.ui.component.ChannelSectionState
import app.svitlograf.ui.component.ChannelStatus
import app.svitlograf.ui.component.LiveDebugAction
import java.io.File
import java.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk")
class MainViewModelTest {
    @Before fun setup() {
        val sampleJson = javaClass.getResource("/sample.json")!!.readText()
        File(ctx.filesDir, "feed.json").writeText(sampleJson)
        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)

        prefs = PreferenceStorage(ctx)
        prefs.updatePlace(prefs.places.first().copy(region = "odeska-oblast", group = "2.1"))

        viewModel = MainViewModel(
            prefs = PreferenceStorage(ctx),
            feedStorage = FeedStorage(ctx),
            platform = AndroidMainPlatform(ctx as Application),
            channels = ChannelChecker(PreferenceStorage(ctx), FeedStorage(ctx), fetcher),
        )
        idle()
    }

    @Test fun regionChangeKeepsGroupThatExistsThere() {
        viewModel.setRegion("kyiv")
        idle()

        assertEquals("kyiv", place.region)
        assertEquals("2.1", place.group)
        assertEquals("kyiv", viewModel.state.value.place.region)
    }

    @Test fun regionChangeDropsMissingGroup() {
        viewModel.setGroup("2.2")
        viewModel.setRegion("kyiv")
        idle()

        assertEquals("kyiv", place.region)
        assertNull(place.group)
    }

    @Test fun tappingSelectedGroupClearsIt() {
        viewModel.setGroup(null)
        idle()

        assertNull(place.group)
        assertNull(viewModel.state.value.place.group)
    }

    @Test fun renameTrimsAndSkipsUnchanged() {
        val placeId = place.id

        viewModel.rename(placeId, "  Дім ")
        idle()

        assertEquals("Дім", place.name)

        val storedBefore = storedPlaces()
        viewModel.rename(placeId, "Дім")
        idle()

        assertEquals(storedBefore, storedPlaces())
    }

    @Test fun renameTargetsGivenPlaceAfterSelectionMoved() {
        val oldId = place.id

        viewModel.addPlace()
        idle()

        val newId = prefs.selectedPlace
        assertTrue(newId != oldId)

        viewModel.rename(oldId, "Стара")
        idle()

        assertEquals("Стара", prefs.place(oldId)!!.name)
        assertEquals("", prefs.place(newId)!!.name)
    }

    @Test fun addPlaceStopsAtMax() {
        repeat(Place.MAX + 1) { viewModel.addPlace() }
        idle()

        assertEquals(Place.MAX, prefs.places.size)
        assertFalse(viewModel.state.value.canAdd)
        assertEquals(Place.MAX, viewModel.state.value.places.size)
    }

    @Test fun deleteSelectsRemainingPlace() {
        viewModel.addPlace()
        idle()
        val addedId = prefs.selectedPlace

        viewModel.deletePlace(addedId)
        idle()

        assertEquals(1, prefs.places.size)
        assertEquals(prefs.places.single().id, prefs.selectedPlace)
        assertEquals(prefs.selectedPlace, viewModel.state.value.place.id)
    }

    @Test fun minutesPersist() {
        viewModel.setReminderMinutes(30)
        idle()

        assertEquals(30, prefs.minutesBefore)
        assertEquals(30, viewModel.state.value.reminderMinutes)
    }

    @Test fun badChannelLinkIsReported() {
        viewModel.attachChannel("привіт")

        val effect = runBlocking { withTimeout(EFFECT_TIMEOUT_MS) { viewModel.effects.first() } }

        assertEquals(MainEffect.BadChannelLink, effect)
        assertNull(place.channel)
        assertEquals(0, fetcher.calls)
    }

    @Test fun attachingChannelStoresAndChecksIt() {
        fetcher.result = ChannelFetcher.Result.Page(channelPage)

        viewModel.attachChannel("https://t.me/svitlobot_DesantniyBylv/116")

        assertEquals("svitlobot_DesantniyBylv", place.channel)
        assertEquals(ChannelStatus.Checking, viewModel.state.value.channel.status)

        idleUntil { viewModel.state.value.channel.status is ChannelStatus.Known }

        val status = viewModel.state.value.channel.status as ChannelStatus.Known
        assertEquals("СвітлоБот ⚡ Desantniy_Bulvar", status.title)
        assertNotNull(prefs.channelState("svitlobot_DesantniyBylv"))
    }

    @Test fun unconfiguredAddressAdoptsTheChannelSchedule() {
        File(ctx.filesDir, "feed.json").writeText(testFeed)
        prefs.updatePlace(place.copy(region = null, group = null))
        viewModel.refresh()
        fetcher.result = ChannelFetcher.Result.Page(schedulePage)

        viewModel.attachChannel("@svitlobot_test")

        idleUntil { place.configured }

        assertEquals("test", place.region)
        assertEquals("1.1", place.group)
    }

    @Test fun configuredAddressKeepsItsSchedule() {
        File(ctx.filesDir, "feed.json").writeText(testFeed)
        viewModel.refresh()
        fetcher.result = ChannelFetcher.Result.Page(schedulePage)

        viewModel.attachChannel("@svitlobot_test")

        idleUntil { viewModel.state.value.channel.status is ChannelStatus.Known }

        assertEquals("odeska-oblast", place.region)
        assertEquals("2.1", place.group)
    }

    @Test fun throwingFetcherDoesNotCrashTheAttach() {
        fetcher.failure = IllegalStateException("bad header")

        viewModel.attachChannel("svitlobot_DesantniyBylv")

        idleUntil { viewModel.state.value.channel.status is ChannelStatus.Failed }

        val status = viewModel.state.value.channel.status as ChannelStatus.Failed
        assertEquals("bad header", status.reason)
        assertEquals("svitlobot_DesantniyBylv", place.channel)
    }

    @Test fun checkFallsBackToTheAddressChannel() {
        fetcher.result = ChannelFetcher.Result.Page(channelPage)
        viewModel.attachChannel("svitlobot_DesantniyBylv")
        idleUntil { viewModel.state.value.channel.status is ChannelStatus.Known }

        viewModel.checkChannel("")

        idleUntil { fetcher.calls == 2 }
        assertEquals("svitlobot_DesantniyBylv", place.channel)
    }

    @Test fun removeChannelClearsIt() {
        fetcher.result = ChannelFetcher.Result.Page(channelPage)
        viewModel.attachChannel("svitlobot_DesantniyBylv")
        idleUntil { viewModel.state.value.channel.status is ChannelStatus.Known }

        viewModel.removeChannel()
        idle()

        assertNull(place.channel)
        assertEquals(ChannelSectionState.NONE, viewModel.state.value.channel)
    }

    @Test fun prefsListenerRefreshesState() {
        PreferenceStorage(ctx).lastError = "boom"
        idle()

        assertEquals("boom", viewModel.state.value.lastError)
    }

    @Test fun liveSwitchStoresTheChoiceAndRefreshesTheCountdown() {
        val platform = FakePlatform(real, canPromoteLive = true)
        val model = viewModelOn(platform)

        model.setLiveCountdown(true)
        idle()

        assertTrue(prefs.liveCountdown)
        assertTrue(model.state.value.liveCountdown)
        assertEquals(1, platform.liveRefreshes)
        assertNoEffectBefore(model, MainEffect.BadChannelLink)
    }

    @Test fun liveSwitchOpensPromotionSettingsOnlyWhenTheChipIsOff() {
        val model = viewModelOn(FakePlatform(real, canPromoteLive = false))

        model.setLiveCountdown(true)

        assertEquals(MainEffect.OpenPromotionSettings, firstEffect(model))
    }

    @Test fun lookIsStoredAndTheWidgetsAreUpdated() {
        val platform = FakePlatform(real)
        val model = viewModelOn(platform)

        model.setLook(WidgetSizeClass.S22, 2)
        idle()

        assertEquals(2, storedInt("look_22"))
        assertEquals(1, platform.widgetUpdates)
        assertEquals(2, model.state.value.widget.looks.index(WidgetSizeClass.S22))
    }

    @Test fun liveDebugIsIgnoredWithoutDebugTools() {
        val platform = FakePlatform(real, debugTools = false)
        val model = viewModelOn(platform)

        model.runLiveDebug(LiveDebugAction.NOW)
        idle()

        assertNull(prefs.debugOutage)
        assertFalse(prefs.liveCountdown)
        assertEquals(0, platform.liveRefreshes)
        assertNull(model.state.value.debug)
    }

    @Test fun liveDebugSetsAndClearsTheFakeOutage() {
        val platform = FakePlatform(real, debugTools = true)
        val model = viewModelOn(platform)

        model.runLiveDebug(LiveDebugAction.SOON)
        idle()

        val outage = prefs.debugOutage!!
        assertTrue(outage.start < outage.end)
        assertTrue(prefs.liveCountdown)
        assertNotNull(model.state.value.debug!!.fakeOutage)

        model.runLiveDebug(LiveDebugAction.CLEAR)
        idle()

        assertNull(prefs.debugOutage)
        assertNull(model.state.value.debug!!.fakeOutage)
        assertEquals(2, platform.liveRefreshes)
    }

    @Test fun syncingStaysOnAtLeastTheMinimumTime() {
        val syncing = MutableStateFlow(false)
        val model = viewModelOn(FakePlatform(real, syncing = syncing))
        idle()

        syncing.value = true
        idle()

        assertTrue(model.state.value.syncing)

        syncing.value = false
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SYNC_STILL_SHOWN_MS))

        assertTrue(model.state.value.syncing)

        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SYNC_DONE_MS))

        assertFalse(model.state.value.syncing)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private lateinit var prefs: PreferenceStorage
    private lateinit var viewModel: MainViewModel
    private val place get() = prefs.place(prefs.selectedPlace)!!

    private val fetcher = FakeChannelFetcher()
    private val channelPage = javaClass.getResource("/svitlobot_channel.html")!!.readText()

    /** One post with a schedule of 03:30–10:30 on 4 Nov 2026, the day [testFeed] publishes. */
    private val schedulePage =
        """<div data-post="svitlobot_test/1"><div class="tgme_widget_message_text">""" +
            """Розклад:<br>на сьогодні, 04.11.2026:<br>03:30 - 10:30</div>""" +
            """<time datetime="2026-11-04T08:00:00+00:00"></time></div>"""

    /** A one-region feed whose only group is off 03:30–10:30 on 4 Nov 2026. */
    private val testFeed: String
        get() {
            val slots = (0 until DaySlots.SLOTS).joinToString(",") { slot ->
                val time = "%02d:%02d".format(slot / 2, slot % 2 * 30)

                """"$time": ${if (slot in 7 until 21) 2 else 1}"""
            }

            return """{"regions":[{"cpu":"test","name_ua":"T","name_en":"T",""" +
                """"schedule":{"1.1":{"2026-11-04":{$slots}}}}]}"""
        }

    private val real: MainPlatform get() = AndroidMainPlatform(ctx as Application)

    private fun viewModelOn(platform: MainPlatform) = MainViewModel(
        prefs = PreferenceStorage(ctx),
        feedStorage = FeedStorage(ctx),
        platform = platform,
        channels = ChannelChecker(PreferenceStorage(ctx), FeedStorage(ctx), fetcher),
    )

    private fun idle() = shadowOf(Looper.getMainLooper()).idle()

    private fun firstEffect(model: MainViewModel): MainEffect =
        runBlocking { withTimeout(EFFECT_TIMEOUT_MS) { model.effects.first() } }

    /** Effects arrive in order: provokes [expected] and checks nothing came before it. */
    private fun assertNoEffectBefore(model: MainViewModel, expected: MainEffect) {
        model.attachChannel("привіт")

        assertEquals(expected, firstEffect(model))
    }

    private fun storedInt(key: String): Int = ctx
        .getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
        .getInt(key, -1)

    /** The check runs on Dispatchers.IO, so wait for it between main looper turns. */
    private fun idleUntil(done: () -> Boolean) {
        repeat(IDLE_TRIES) {
            idle()
            if (done()) return

            Thread.sleep(IDLE_SLEEP_MS)
        }

        fail("timed out")
    }

    private fun storedPlaces(): String? = ctx
        .getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
        .getString("places", null)

    /** The real platform, with the parts a test decides and the calls it counts replaced. */
    private class FakePlatform(
        real: MainPlatform,
        override val canPromoteLive: Boolean? = null,
        override val debugTools: Boolean = false,
        override val syncing: Flow<Boolean> = flowOf(false),
    ) : MainPlatform by real {
        var liveRefreshes = 0
        var widgetUpdates = 0

        override fun refreshLive() {
            liveRefreshes++
        }

        override fun updateWidgets() {
            widgetUpdates++
        }
    }

    private class FakeChannelFetcher : ChannelFetcher {
        var result: ChannelFetcher.Result = ChannelFetcher.Result.Failed("not set")
        var calls = 0
        var failure: RuntimeException? = null

        override suspend fun fetch(name: String): ChannelFetcher.Result {
            calls++
            failure?.let { error -> throw error }

            return result
        }
    }

    private companion object {
        const val EFFECT_TIMEOUT_MS = 1_000L
        const val IDLE_TRIES = 100
        const val IDLE_SLEEP_MS = 20L

        /** Under the 900 ms the indicator stays, allowing for the real time the test took. */
        const val SYNC_STILL_SHOWN_MS = 300L
        const val SYNC_DONE_MS = 1_000L
    }
}
