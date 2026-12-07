package app.svitlograf.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.BuildConfig
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.storage.PublishedPreview
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The widget picker's generated previews: when they're published again, and what they show. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetPreviewPublisherTest {
    @Test fun publishesWhenTheLauncherHasNone() {
        assertTrue(due(PublishedPreview(SIGNATURE, atMs = NOW), SIGNATURE, hasPreviews = false))
    }

    @Test fun publishesTheFirstTime() {
        assertTrue(due(published = null, SIGNATURE))
    }

    @Test fun keepsCurrentPreviews() {
        assertFalse(due(PublishedPreview(SIGNATURE, atMs = 0), SIGNATURE))
    }

    @Test fun publishesAfterAnUpdateEvenWithinTheGap() {
        val published = PublishedPreview("1.5|a|b", atMs = NOW - MINUTE_MS)

        assertTrue(due(published, "2.5|a|b"))
    }

    @Test fun waitsOutTheGapForOtherChanges() {
        val published = PublishedPreview("1.5|a|b", atMs = NOW - 19 * MINUTE_MS)

        assertFalse(due(published, "1.5|a|c"))
    }

    @Test fun publishesOtherChangesAfterTheGap() {
        val published = PublishedPreview("1.5|a|b", atMs = NOW - 20 * MINUTE_MS)

        assertTrue(due(published, "1.5|a|c"))
    }

    @Test fun signatureStartsWithTheBuildAndIsStable() {
        val first = signature(data())
        val second = signature(data())

        assertEquals(first, second)
        assertTrue(first.startsWith("${BuildConfig.VERSION_CODE}."))
    }

    @Test fun signatureFollowsTheGroup() {
        assertNotEquals(signature(data(group = "2.1")), signature(data(group = "1.1")))
    }

    @Test fun signatureFollowsThePowerState() {
        val on = signature(data(now = LocalDateTime(2026, 11, 4, 13, 10)))
        val off = signature(data(now = LocalDateTime(2026, 11, 4, 15, 0)))

        assertNotEquals(on, off)
    }

    @Test fun signatureFollowsTheLanguage() {
        val english = signature(data(language = AppLanguage.ENGLISH))
        val ukrainian = signature(data(language = AppLanguage.UKRAINIAN))

        assertNotEquals(english, ukrainian)
    }

    @Test fun signatureFollowsTheAppLooks() {
        val before = signature(data())

        PreferenceStorage(ctx).widgets.setAppLook(WidgetSizeClass.S22, index = 2)

        assertNotEquals(before, signature(data()))
    }

    @Test fun signatureFollowsTheDemoVersusARealAddress() {
        val demo = signature(WidgetData.demo(AppLanguage.ENGLISH))

        assertTrue(demo.contains("|demo|"))
        assertNotEquals(demo, signature(data()))
    }

    @Test fun pickerDataIsTheDemoUntilAnAddressHasASchedule() {
        val data = WidgetData.forPicker(ctx, preset = null)

        assertTrue(data.demo)
    }

    @Test fun aPresetsLookReplacesTheAppsAtItsSize() {
        val data = WidgetData.forPicker(ctx, WidgetPreset.DIAL)

        assertEquals(0, data.looks.index(WidgetSizeClass.S22))
        assertEquals(
            WidgetSizeClass.S22.defaultIndex,
            WidgetData.forPicker(ctx, preset = null).looks.index(WidgetSizeClass.S22),
        )
    }

    @Test fun demoShowsNoClock() {
        val state = WidgetState.create(
            ctx,
            WidgetData.demo(AppLanguage.ENGLISH),
            widthDp = 250,
            heightDp = 160,
        )
        val countdown = state.countdown!!

        assertEquals("Group 2.1", state.header.subtitle)
        assertEquals("Off at 14:00", countdown.label)
        assertNull(countdown.endElapsed)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val region = FeedParser
        .parse(javaClass.getResource("/sample.json")!!.readText())
        .region("odeska-oblast")!!

    private fun due(
        published: PublishedPreview?,
        signature: String,
        hasPreviews: Boolean = true,
    ) = WidgetPreviewPublisher.isDue(published, signature, NOW, hasPreviews)

    private fun signature(data: WidgetData) =
        WidgetPreviewPublisher.signature(ctx, data, PreferenceStorage(ctx))

    private fun data(
        group: String = "2.1",
        now: LocalDateTime = LocalDateTime(2026, 11, 4, 13, 10),
        language: AppLanguage = AppLanguage.ENGLISH,
    ) = WidgetData.from(
        PreferenceStorage(ctx),
        Place(id = 1, name = "Home", region = region.id, group = group),
        region,
        language,
        now,
    )

    private companion object {
        const val SIGNATURE = "1.5|a|b"
        const val NOW = 100_000_000L
        const val MINUTE_MS = 60_000L
    }
}
