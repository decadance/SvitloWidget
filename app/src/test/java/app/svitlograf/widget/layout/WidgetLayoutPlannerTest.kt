package app.svitlograf.widget.layout

import android.content.Context
import android.view.View
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetRender
import app.svitlograf.widget.WidgetState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.plus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Lays the real widget out at every launcher size and checks that what WidgetLayoutPlanner picks
 * actually fits.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "uk-w411dp-h891dp-xxhdpi")
class WidgetLayoutPlannerTest {
    @Test fun fitsAtEverySize() {
        sweep(odesa, "today only")
        sweep(withTomorrow(odesa), "today+tomorrow")
        sweep(
            Region(odesa.id, odesa.nameUk, odesa.nameEn, emergency = true, groups = odesa.groups),
            "emergency",
        )
    }

    @Test fun fitsWithLargerFont() {
        RuntimeEnvironment.setFontScale(1.3f)

        sweep(odesa, "today only")
        sweep(withTomorrow(odesa), "today+tomorrow")
    }

    @Test fun fitsWithTheBigCountdown() {
        bigSweep(withTomorrow(odesa), "today+tomorrow")

        RuntimeEnvironment.setFontScale(1.3f)

        bigSweep(withTomorrow(odesa), "today+tomorrow at 1.3")
    }

    @Test fun theBigCountdownTakesOneListRowAtLeast() {
        val content = WidgetContent(
            intervalLines = listOf(1, 1),
            alertLines = 0,
            upcomingCount = 4,
            bigCountdown = true,
        )

        val chosen = WidgetLayoutPlanner.choose(WidgetSize(340, 330, fontScale = 1f), content)

        assertTrue("rows: ${chosen.upcomingRowCount}", chosen.upcomingRowCount >= 1)
    }

    @Test fun twoCellWidgetKeepsBothBarsAndTheTodayLine() {
        val chosen = WidgetLayoutPlanner.choose(
            size = WidgetSize(widthDp = 340, heightDp = 205, fontScale = 1f),
            content = WidgetContent(intervalLines = listOf(1), alertLines = 0, upcomingCount = 0),
        )

        assertEquals(
            WidgetLayout(
                showTomorrow = true,
                showBarLabels = true,
                showHourScale = false,
                intervalTextCount = 1,
            ),
            chosen,
        )

        val shown = shown(odesa, heightDp = 205)

        assertEquals(1, shown.lines)
        assertEquals(0, shown.listRows)
    }

    @Test fun tallWidgetShowsUpcomingOutagesInsteadOfEmptySpace() {
        val tall = shown(withTomorrow(odesa), heightDp = 420)

        assertTrue("list rows: ${tall.listRows}", tall.listRows >= 3)
        // The interval lines stay above the list when there's room.
        assertTrue("lines: ${tall.lines}", tall.lines >= 1)

        // Whatever is left after the list makes the bars thicker, not blank space.
        val huge = WidgetLayoutPlanner.choose(
            size = WidgetSize(widthDp = 340, heightDp = 600, fontScale = 1f),
            content = WidgetContent(
                intervalLines = listOf(1, 1),
                alertLines = 0,
                upcomingCount = 4,
            ),
        )

        assertEquals(4, huge.upcomingRowCount)
        assertEquals(26f, huge.barHeightDp)
        assertTrue(huge.largeStatus)
    }

    @Test fun powerTotalFollowsTheIntervals() {
        for (heightDp in listOf(205, 460)) {
            val intervals = WidgetState.create(ctx, data(odesa), widthDp = 340, heightDp).intervals

            assertNotNull("h=$heightDp: $intervals", intervals)
            assertTrue("h=$heightDp: $intervals", intervals!!.endsWith(" · світло 13 год"))
        }
    }

    @Test fun shortWidgetDropsTimelineThenPill() {
        val noTimeline = shown(odesa, heightDp = 130)

        assertTrue(noTimeline.pill)
        assertFalse(noTimeline.timeline)

        val mini = shown(odesa, heightDp = 90)

        assertFalse(mini.pill)
    }

    @Test fun narrowWidgetUsesShortCountdownLabel() {
        assertEquals("до 10:30 · ", shown(odesa, heightDp = 260, widthDp = 200).label)
        assertEquals(
            "Увімкнуть о 10:30 · через ",
            shown(odesa, heightDp = 260, widthDp = 340).label,
        )
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val feed = FeedParser.parse(javaClass.getResource("/sample.json")!!.readText())
    private val odesa = feed.region("odeska-oblast")!!
    private val morning = LocalDateTime(2026, 11, 4, 9, 12)

    private fun withTomorrow(region: Region) = Region(
        region.id,
        region.nameUk,
        region.nameEn,
        region.emergency,
        region.groups.mapValues { (_, days) ->
            days + days.map { DaySlots(it.date.plus(1, DateTimeUnit.DAY), it.off.reversedArray()) }
        },
    )

    private fun data(region: Region, looks: WidgetLooks = WidgetLooks()): WidgetData {
        val place = Place(id = 1, name = "", region = region.id, group = "2.1")

        return WidgetData.from(
            PreferenceStorage(ctx),
            place,
            region,
            LanguageManager.selected(ctx),
            morning,
            looks,
        )
    }

    /** What the widget shows at this size, from the state it is composed from. */
    private fun shown(region: Region, heightDp: Int, widthDp: Int = 340): Shown {
        val state = WidgetState.create(ctx, data(region), widthDp, heightDp)

        return Shown(
            lines = state.intervals?.lines()?.size ?: 0,
            listRows = state.upcoming?.rows?.size ?: 0,
            pill = state.countdown != null,
            timeline = state.timeline != null,
            label = state.countdown?.label,
        )
    }

    /**
     * The height the composed widget's content takes, dp: with an unspecified height the
     * fillMaxSize root wraps its children instead of filling the widget.
     */
    private fun contentHeightDp(
        region: Region,
        heightDp: Int,
        widthDp: Int,
        looks: WidgetLooks = WidgetLooks(),
    ): Float {
        val root = WidgetRender.inflateClassic(ctx, data(region, looks), widthDp, heightDp)
        val density = ctx.resources.displayMetrics.density

        root.measure(
            View.MeasureSpec.makeMeasureSpec((widthDp * density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
        )

        return root.measuredHeight / density
    }

    private fun sweep(region: Region, name: String) {
        // Below the header itself (~80dp) there's nothing left to drop.
        val minimum = contentHeightDp(region, heightDp = 40, widthDp = 340)

        for (widthDp in listOf(180, 250, 340, 420)) {
            for (heightDp in 80..520 step 10) {
                val used = contentHeightDp(region, heightDp, widthDp)
                if (heightDp >= minimum) {
                    assertTrue(
                        "$name w=$widthDp h=$heightDp uses ${used}dp",
                        used <= heightDp + 0.5f,
                    )
                }
            }
        }
    }

    /** The sweep for the 4×3+ sizes with the big countdown instead of the pill. */
    private fun bigSweep(region: Region, name: String) {
        val looks = WidgetSizeClass.S43.looks
        val big = WidgetLooks().with(WidgetSizeClass.S43, looks.indexOf(WidgetLook.BIG_COUNTDOWN))

        for (widthDp in listOf(300, 340, 420)) {
            for (heightDp in 270..520 step 10) {
                val used = contentHeightDp(region, heightDp, widthDp, big)

                assertTrue(
                    "$name w=$widthDp h=$heightDp uses ${used}dp",
                    used <= heightDp + 0.5f,
                )
            }
        }
    }

    private class Shown(
        val lines: Int,
        val listRows: Int,
        val pill: Boolean,
        val timeline: Boolean,
        val label: String?,
    )
}
