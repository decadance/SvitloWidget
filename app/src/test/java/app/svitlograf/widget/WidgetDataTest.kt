package app.svitlograf.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.component.WidgetPreviewState
import app.svitlograf.widget.ui.WidgetScreen
import kotlinx.coroutines.runBlocking
import kotlin.math.abs
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What a widget render is made of: a preview's clocks, and the size class the looks follow. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class WidgetDataTest {
    @Test fun aPreviewComposedLaterCountsDownToTheSameMoment() {
        val now = ScheduleCalculator.now()
        val next = LocalDateTime.parse("2026-11-04T14:00:00")

        // Built five minutes ago, composed now, against one built now: same remaining time.
        val fiveMinutesAgo = ScheduleCalculator.fromEpochMillis(
            ScheduleCalculator.epochMillis(now) - FIVE_MINUTES_MS,
        )
        val late = WidgetData.of(preview(fiveMinutesAgo))
        val fresh = WidgetData.of(preview(now))

        val lateEnd = late.elapsedNow + ScheduleCalculator.millisBetween(late.now, next)
        val freshEnd = fresh.elapsedNow + ScheduleCalculator.millisBetween(fresh.now, next)

        assertTrue("${abs(lateEnd - freshEnd)} ms apart", abs(lateEnd - freshEnd) < TOLERANCE_MS)
    }

    @Test fun thePortraitSizeKeepsTheLookWhenTheDrawnSizeIsWider() {
        // A 2x1 widget (portrait 180 x 100) drawn 290 dp wide in landscape would be a 4x1.
        val withOptions = texts(status(), 290, 100, bundle(width = 180, height = 100))
        val without = texts(status(), 290, 100, Bundle.EMPTY)

        assertTrue(withOptions.toString(), "until 14:00" in withOptions)
        assertFalse(without.toString(), "until 14:00" in without)
    }

    @Test fun aResizeInsideASessionChangesTheLook() {
        // The session's options change on a resize, with no new data: the look follows.
        val twoByOne = bundle(width = 180, height = 100)
        val fourByTwo = bundle(width = 340, height = 210)

        assertTrue("until 14:00" in texts(status(), 180, 100, twoByOne))
        assertFalse("until 14:00" in texts(status(), 340, 210, fourByTwo))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val region = FeedParser
        .parse(javaClass.getResource("/sample.json")!!.readText())
        .region("odeska-oblast")!!

    /** 2x1 widgets show the Status look. */
    private fun status() = WidgetData.from(
        PreferenceStorage(ctx),
        Place(id = 1, name = "", region = region.id, group = "2.1"),
        region,
        AppLanguage.ENGLISH,
        LocalDateTime(2026, 11, 4, 13, 10),
        WidgetLooks().with(WidgetSizeClass.S21, index = 0),
    )

    private fun bundle(width: Int, height: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, width)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, height)
    }

    /** Every text of the widget drawn at [widthDp] x [heightDp] with the launcher's [options]. */
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    private fun texts(
        data: WidgetData,
        widthDp: Int,
        heightDp: Int,
        options: Bundle,
    ): List<String> {
        val views = runBlocking {
            GlanceRemoteViews()
                .compose(ctx, DpSize(widthDp.dp, heightDp.dp), appWidgetOptions = options) {
                    WidgetScreen(data, clicks = null)
                }
                .remoteViews
        }

        return textViews(views.apply(ctx, FrameLayout(ctx))).map { it.text.toString() }
    }

    private fun textViews(view: View): List<TextView> = when (view) {
        is TextView -> listOf(view)
        is ViewGroup -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun preview(now: LocalDateTime) = WidgetPreviewState(
        place = null,
        region = null,
        manyPlaces = false,
        fetchedAt = 0,
        language = AppLanguage.ENGLISH,
        channel = null,
        now = now,
    )

    private companion object {
        const val FIVE_MINUTES_MS = 300_000L
        const val TOLERANCE_MS = 2_000L
    }
}
