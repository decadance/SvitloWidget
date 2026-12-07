package app.svitlograf.widget.look

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetFont
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Fitted text sizes stay in upstream's autosize ranges, at the smallest sizes and big fonts. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LookFitTest {
    @Test fun sizesStayInRangeAtTheClassPreviewSize() = sweep(fontScale = 1f, small = false)

    @Test fun sizesStayInRangeAtTheSmallestSizes() = sweep(fontScale = 1f, small = true)

    @Test fun sizesStayInRangeWithALargerFont() = sweep(fontScale = 1.3f, small = true)

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val region = FeedParser
        .parse(javaClass.getResource("/sample.json")!!.readText())
        .region("odeska-oblast")!!

    private fun sweep(fontScale: Float, small: Boolean) {
        RuntimeEnvironment.setFontScale(fontScale)

        WidgetSizeClass.entries.forEach { size ->
            size.looks.filterNot { it.classic }.forEach { look ->
                sizes(size, small).forEach { (width, height) ->
                    check(size, look, width, height)
                }
            }
        }
    }

    private fun sizes(size: WidgetSizeClass, small: Boolean): List<Pair<Int, Int>> =
        if (small) SMALLEST.getValue(size) else listOf(size.previewWidthDp to size.previewHeightDp)

    private fun check(size: WidgetSizeClass, look: WidgetLook, width: Int, height: Int) {
        val data = WidgetData.from(
            PreferenceStorage(ctx),
            Place(id = 1, name = "", region = region.id, group = "2.1"),
            region,
            AppLanguage.ENGLISH,
            LocalDateTime(2026, 11, 4, 13, 10),
            WidgetLooks().with(size, size.looks.indexOf(look)),
        )
        val state = LookState.create(ctx, data, width, height)!!
        val label = "$look ${width}x$height"

        TIMER_RANGES[look]?.let { range ->
            assertTrue("$label timer ${state.timer.textSizeSp}", state.timer.textSizeSp in range)
        }
        if (look == WidgetLook.TIME) {
            assertTrue("$label time ${state.texts.timeSp}", state.texts.timeSp in 10f..28f)
        }

        val timer = state.timer.endElapsed
        if (timer != null) {
            val sample = TextFitter.timerSample(timer - data.elapsedNow)
            val typeface = WidgetFont.DISPLAY.typeface(state.timer.style.weight)
            val fits = TextFitter.widthDp(ctx, sample, state.timer.textSizeSp, typeface)

            val atMinimum = state.timer.textSizeSp <= TIMER_RANGES.getValue(look).start

            assertTrue("$label sample $sample is ${fits}dp", fits <= width || atMinimum)
        }
    }

    private companion object {
        /** The smallest launcher sizes of each class, dp. */
        val SMALLEST = mapOf(
            WidgetSizeClass.S11 to listOf(40 to 40, 140 to 140),
            WidgetSizeClass.S21 to listOf(150 to 40),
            WidgetSizeClass.S12 to listOf(40 to 150),
            WidgetSizeClass.S22 to listOf(150 to 150),
            WidgetSizeClass.S41 to listOf(280 to 40),
            WidgetSizeClass.S42 to listOf(280 to 150),
            WidgetSizeClass.S43 to listOf(280 to 270),
        )

        val TIMER_RANGES = mapOf(
            WidgetLook.SHAPE to 8f..15f,
            WidgetLook.RING to 8f..14f,
            WidgetLook.STATUS to 13f..13f,
            WidgetLook.COUNTDOWN_BAR to 12f..30f,
            WidgetLook.PILL to 10f..22f,
            WidgetLook.DAY to 8f..15f,
            WidgetLook.COLUMN to 8f..18f,
            WidgetLook.DIAL to 12f..26f,
            WidgetLook.COUNTDOWN to 12f..34f,
            WidgetLook.TWO_DAYS to 13f..13f,
            WidgetLook.BAR to 20f..20f,
            WidgetLook.NO_BACKGROUND to 15f..15f,
            WidgetLook.WIDE_COUNTDOWN to 12f..38f,
            WidgetLook.WIDE_DIAL to 12f..32f,
        )
    }
}
