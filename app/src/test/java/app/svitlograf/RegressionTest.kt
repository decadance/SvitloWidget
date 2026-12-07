package app.svitlograf

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.R as GlanceR
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.ScheduleChange
import app.svitlograf.schedule.FeedParser
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.schedule.ScheduleChangeDetector
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetState
import app.svitlograf.widget.timeline.TimelineContent
import app.svitlograf.widget.timeline.TimelinePainter
import app.svitlograf.widget.timeline.TimelineStyle
import java.io.File
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Bugs fixed in 1.1.3. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class RegressionTest {
    @Test fun pickingAScheduleAgainDoesNotAnnounceItAsNew() {
        val today = ScheduleCalculator.now().date
        File(ctx.filesDir, "feed.json").writeText(sample.replace("2026-11-04", today.toString()))

        val prefs = PreferenceStorage(ctx)
        val place = prefs.places.first().copy(region = "odeska-oblast", group = "2.1")
        prefs.updatePlace(place)
        // Followed a few days ago, then switched away: only old days are remembered.
        prefs.setSeen(
            region = "odeska-oblast",
            group = "2.1",
            signatures = mapOf(today.minus(3, DateTimeUnit.DAY) to "0".repeat(DaySlots.SLOTS)),
        )

        prefs.reseed(place, FeedStorage(ctx).load(), today)

        val region = FeedStorage(ctx).load()!!.region("odeska-oblast")!!
        assertTrue(region.days("2.1").any { it.date == today })

        val seen = prefs.seen(region = "odeska-oblast", group = "2.1")!!
        assertEquals(
            emptyList<ScheduleChange>(),
            ScheduleChangeDetector.changes(seen, region, group = "2.1", today = today),
        )
    }

    @Test fun unreadableAddressListStartsOverInsteadOfCrashing() {
        savePreference("places", "{broken")

        val prefs = PreferenceStorage(ctx)

        assertEquals(1, prefs.places.size)
        assertFalse(prefs.places.single().configured)
        assertEquals(prefs.places.single().id, prefs.selectedPlace)
    }

    @Test fun countdownSurvivesTheClockChange() {
        // 25 Oct 2026, 04:00 -> 03:00 in Kyiv: 01:00 to 05:00 is five real hours.
        val acrossClockChange = ScheduleCalculator.millisBetween(
            LocalDateTime(2026, 10, 25, 1, 0),
            LocalDateTime(2026, 10, 25, 5, 0),
        )
        assertEquals(5 * 3_600_000L, acrossClockChange)

        val ordinaryHour = ScheduleCalculator.millisBetween(
            LocalDateTime(2026, 11, 4, 13, 0),
            LocalDateTime(2026, 11, 4, 14, 0),
        )
        assertEquals(3_600_000L, ordinaryHour)
    }

    @Test fun pinCallbackDoesNotOverrideTheConfigScreenChoice() {
        val prefs = PreferenceStorage(ctx)
        val work = prefs.addPlace("Work")
        prefs.bindWidget(widgetId = 7, placeId = work.id)

        fun pinned(widgetId: Int, placeId: Int) = Widget().onReceive(
            ctx,
            Intent(ctx, Widget::class.java)
                .setAction(Widget.ACTION_PINNED)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .putExtra(Widget.EXTRA_PLACE, placeId),
        )

        pinned(widgetId = 7, placeId = 1)

        assertEquals(work.id, prefs.placeForWidget(7)?.id)

        WorkManagerTestInitHelper.initializeTestWorkManager(ctx)
        val widgetManager = shadowOf(AppWidgetManager.getInstance(ctx))
        val fresh = widgetManager.createWidget(
            Widget::class.java,
            GlanceR.layout.glance_default_loading_layout,
        )

        assertFalse(prefs.isBound(fresh))

        pinned(widgetId = fresh, placeId = work.id)

        assertEquals(work.id, prefs.placeForWidget(fresh)?.id)
        assertTrue(prefs.isBound(fresh))
    }

    @Test fun regionWithoutTodaysScheduleSaysSoInsteadOfAskingToRefresh() {
        val region = FeedParser.parse(sample).region("odeska-oblast")!!
        val prefs = PreferenceStorage(ctx)

        fun label(): String {
            val now = LocalDateTime(2026, 12, 1, 12, 0)
            val place = Place(id = 1, name = "", region = region.id, group = "2.1")
            val data = WidgetData.from(prefs, place, region, LanguageManager.selected(ctx), now)

            val state = WidgetState.create(ctx, data, widthDp = 340, heightDp = 260)

            return state.countdown!!.label
        }

        prefs.fetchedAt = System.currentTimeMillis()

        assertEquals("No schedule published for today", label())

        prefs.fetchedAt = System.currentTimeMillis() - 2 * 3_600_000

        assertEquals("No data for today — tap ↻", label())
    }

    @Test fun corruptedSeenJsonReturnsNullInsteadOfCrashing() {
        savePreference("seen_kyiv_1.1", "{broken")

        assertEquals(null, PreferenceStorage(ctx).seen(region = "kyiv", group = "1.1"))
    }

    @Test fun timelineSkipsEmptyBitmapLayers() {
        val today = LocalDate(2026, 11, 4)
        val now = LocalDateTime(2026, 11, 4, 12, 0)
        val allOn = DaySlots(today, BooleanArray(DaySlots.SLOTS))
        val tomorrow = DaySlots(
            today.plus(1, DateTimeUnit.DAY),
            BooleanArray(DaySlots.SLOTS) { it < 4 },
        )

        fun content(todaySlots: DaySlots?, tomorrowSlots: DaySlots?) = TimelineContent(
            todaySlots,
            tomorrowSlots,
            now,
            todayLabel = "Today",
            tomorrowLabel = "Tomorrow",
            noScheduleLabel = "no schedule",
        )

        val bothDays = TimelinePainter(
            content(allOn, tomorrow),
            timelineStyle(showTomorrow = true, showBarLabels = true, showHourScale = true),
        ).paint()

        assertEquals(null, bothDays.track)
        assertTrue(
            bothDays.on != null &&
                bothDays.off != null &&
                bothDays.marker != null &&
                bothDays.text != null,
        )

        val noOutagesToday = TimelinePainter(
            content(allOn, null),
            timelineStyle(showTomorrow = false, showBarLabels = false, showHourScale = false),
        ).paint()

        assertEquals(null, noOutagesToday.track)
        assertEquals(null, noOutagesToday.off)
        assertEquals(null, noOutagesToday.text)
        assertTrue(noOutagesToday.on != null && noOutagesToday.marker != null)

        val noData = TimelinePainter(
            content(null, null),
            timelineStyle(showTomorrow = true, showBarLabels = false, showHourScale = false),
        ).paint()

        assertEquals(null, noData.on)
        assertEquals(null, noData.off)
        assertEquals(null, noData.marker)
        assertTrue(noData.track != null && noData.text != null)
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val sample = javaClass.getResource("/sample.json")!!.readText()

    private fun savePreference(key: String, value: String) {
        ctx.getSharedPreferences(PreferenceStorage.NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(key, value)
            .commit()
    }

    private fun timelineStyle(
        showTomorrow: Boolean,
        showBarLabels: Boolean,
        showHourScale: Boolean,
    ) = TimelineStyle(
        widthPx = 300,
        density = 2f,
        showTomorrow = showTomorrow,
        showBarLabels = showBarLabels,
        showHourScale = showHourScale,
    )
}
