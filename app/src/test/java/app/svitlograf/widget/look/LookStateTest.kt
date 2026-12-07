package app.svitlograf.widget.look

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.schedule.FeedParser
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.TimerStyle
import app.svitlograf.widget.WidgetData
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What the Material 3 looks show: texts, countdown and masks, for the sample schedule. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "en")
class LookStateTest {
    @Test @Config(sdk = [30]) fun thereAreNoLooksBeforeAndroid12() {
        assertNull(state(WidgetLook.SHAPE))
    }

    @Test fun theClassicChoicesAreNotLooks() {
        assertNull(state(WidgetLook.CLASSIC))
        assertNull(state(WidgetLook.BIG_COUNTDOWN))
        assertNull(state(WidgetLook.COUNTDOWN_PILL))
    }

    @Test fun everyLookSaysWhatComesNext() {
        looks.forEach { look ->
            val state = state(look)!!

            assertEquals(look.toString(), Power.ON, state.power)
            assertEquals(look.toString(), "Power is on", state.texts.status)
            assertEquals(look.toString(), "14:00", state.texts.time)
            if (look != WidgetLook.NO_BACKGROUND) {
                assertEquals(look.toString(), "Off at 14:00", state.texts.label)
            }
            assertEquals(look.toString(), "until 14:00", state.texts.until)
            assertEquals(look.toString(), "until", state.texts.untilWord)
            assertEquals(look.toString(), "Off at\n14:00", state.texts.twoLine)
        }
    }

    @Test fun theNoBackgroundLookLabelsItsCountdown() {
        assertEquals("Off at 14:00 · in ", state(WidgetLook.NO_BACKGROUND)!!.texts.label)
    }

    @Test fun lookWithACountdownFitsItsTextInsideItsRange() {
        TIMER_RANGES.forEach { (look, range) ->
            val timer = state(look)!!.timer

            assertNotNull(look.toString(), timer.endElapsed)
            assertTrue("$look ${timer.textSizeSp}", timer.textSizeSp in range)
        }
    }

    @Test fun theTimerLayoutsAreUpstreamsWeights() {
        assertEquals(TimerStyle.REGULAR, state(WidgetLook.STATUS)!!.timer.style)
        assertEquals(TimerStyle.REGULAR, state(WidgetLook.WIDE_COUNTDOWN)!!.timer.style)
        assertEquals(TimerStyle.SHADOW, state(WidgetLook.NO_BACKGROUND)!!.timer.style)
        assertEquals(TimerStyle.MEDIUM, state(WidgetLook.DIAL)!!.timer.style)
        assertEquals(TimerStyle.SEMIBOLD, state(WidgetLook.SHAPE)!!.timer.style)
        assertEquals(TimerStyle.SEMIBOLD, state(WidgetLook.TWO_DAYS)!!.timer.style)
    }

    @Test fun theCountdownRunsToTheSwitchOnTheElapsedClock() {
        val data = data(WidgetLook.COUNTDOWN)
        val timer = state(data, WidgetLook.COUNTDOWN)!!.timer

        assertEquals(data.elapsedNow + 50 * 60_000L, timer.endElapsed)
    }

    @Test fun theTimeLookHasNoCountdown() {
        val state = state(WidgetLook.TIME)!!

        assertNull(state.timer.endElapsed)
        assertTrue(state.texts.timeSp in 10f..28f)
        assertTrue(state.texts.untilWordSp in 8f..12f)
    }

    @Test fun masksAreDrawnForTheLooksThatHaveThem() {
        val withMasks = listOf(
            WidgetLook.RING,
            WidgetLook.COUNTDOWN_BAR,
            WidgetLook.DAY,
            WidgetLook.DIAL,
            WidgetLook.COUNTDOWN,
            WidgetLook.TWO_DAYS,
            WidgetLook.BAR,
            WidgetLook.WIDE_COUNTDOWN,
            WidgetLook.WIDE_DIAL,
        )

        looks.forEach { look ->
            val masks = state(look)!!.masks

            if (look in withMasks) {
                assertNotNull(look.toString(), masks?.today)
            } else {
                assertNull(look.toString(), masks)
            }
        }
        assertNotNull(state(WidgetLook.TWO_DAYS)!!.masks?.tomorrow)
        assertNull(state(WidgetLook.DIAL)!!.masks?.tomorrow)
    }

    @Test fun whileOffTheTextsNameTheReturn() {
        val data = data(WidgetLook.COUNTDOWN, now = AFTERNOON)
        val state = state(data, WidgetLook.COUNTDOWN)!!

        assertEquals(Power.OFF, state.power)
        assertEquals("Power is off", state.texts.status)
        assertEquals("Back at 18:00", state.texts.label)
        assertEquals("On at\n18:00", state.texts.twoLine)
    }

    @Test fun aSwitchAtMidnightSaysTwentyFourHundredAndNotTomorrow() {
        val last = DaySlots(DAY, BooleanArray(DaySlots.SLOTS) { it >= 44 })
        val next = DaySlots(DAY.plusOneDay(), BooleanArray(DaySlots.SLOTS))
        val region = Region("r", "", "", false, mapOf("1.1" to listOf(last, next)))
        val data = data(WidgetLook.COUNTDOWN, region, "1.1", LocalDateTime(2026, 11, 4, 23, 0))

        val texts = state(data, WidgetLook.COUNTDOWN)!!.texts

        assertEquals("24:00", texts.time)
        assertEquals("until", texts.untilWord)
        assertEquals("Back at 24:00", texts.label)
    }

    @Test fun aSwitchTomorrowSaysSo() {
        val day = DaySlots(DAY, BooleanArray(DaySlots.SLOTS) { it >= 30 })
        val tomorrow = DaySlots(DAY.plusOneDay(), BooleanArray(DaySlots.SLOTS) { it in 0..9 })
        val region = Region("r", "", "", false, mapOf("1.1" to listOf(day, tomorrow)))
        val data = data(WidgetLook.COUNTDOWN, region, "1.1", LocalDateTime(2026, 11, 4, 16, 0))

        val texts = state(data, WidgetLook.COUNTDOWN)!!.texts

        assertEquals("until tmrw", texts.untilWord)
        assertEquals("Back tomorrow at 05:00", texts.label)
        assertEquals("until 05:00 tmrw", texts.until)
    }

    @Test fun withoutAnAddressTheLookIsIdle() {
        val place = Place(id = 1, name = "", region = null, group = null)
        val data = WidgetData.from(
            PreferenceStorage(ctx),
            place,
            null,
            AppLanguage.ENGLISH,
            MORNING,
            looks = WidgetLooks().with(WidgetSizeClass.S22, 1),
        )

        val state = state(data, WidgetLook.COUNTDOWN)!!

        assertEquals(Power.UNKNOWN, state.power)
        assertEquals("Set up the widget", state.texts.status)
        assertEquals("—", state.texts.time)
        assertEquals("", state.texts.untilWord)
        assertNull(state.timer.endElapsed)
        assertEquals(state.texts.label, state.texts.until)
        assertEquals("Tap to choose your region and group", state.texts.label)
    }

    @Test fun anIdleLookUsesUpstreamsThreeTexts() {
        val noSchedule = Region("r", "", "", false, mapOf("1.1" to emptyList()))
        val data = data(WidgetLook.COUNTDOWN, noSchedule, "1.1", MORNING)

        // No schedule for today and a feed that is stale: still "not published", never "tap ↻".
        assertEquals(
            "No schedule published for today",
            state(data, WidgetLook.COUNTDOWN)!!.texts.label,
        )
    }

    @Test fun theDemosNoBackgroundLabelDoesNotEndInAnOpenCountdown() {
        val looks = WidgetLooks().with(WidgetSizeClass.S41, 1)
        val data = WidgetData.demo(AppLanguage.ENGLISH, DAY, looks)

        val label = state(data, WidgetLook.NO_BACKGROUND)!!.texts.label

        assertEquals("Off at 14:00", label)
    }

    @Test fun theDemoNamesTheSwitchButDoesNotCountDown() {
        val looks = WidgetLooks().with(WidgetSizeClass.S22, 1)
        val data = WidgetData.demo(AppLanguage.ENGLISH, DAY, looks)

        val state = state(data, WidgetLook.COUNTDOWN)!!

        assertEquals("14:00", state.texts.time)
        assertNull(state.timer.endElapsed)
    }

    @Test fun textsFollowTheAppLanguage() {
        val data = data(WidgetLook.COUNTDOWN, language = AppLanguage.UKRAINIAN)

        val state = state(data, WidgetLook.COUNTDOWN)!!

        assertEquals("Сьогодні", state.texts.today)
        assertEquals("Завтра", state.texts.tomorrow)
        assertFalse(state.texts.status.startsWith("Power"))
    }

    private val ctx: Context get() = ApplicationProvider.getApplicationContext()

    private val region = FeedParser
        .parse(javaClass.getResource("/sample.json")!!.readText())
        .region("odeska-oblast")!!

    private val looks = WidgetSizeClass.entries
        .flatMap { it.looks }
        .filterNot { it.classic }

    private fun LocalDate.plusOneDay() = LocalDate.fromEpochDays(toEpochDays() + 1)

    private fun data(
        look: WidgetLook,
        region: Region = this.region,
        group: String = "2.1",
        now: LocalDateTime = MORNING,
        language: AppLanguage = AppLanguage.ENGLISH,
    ): WidgetData {
        val size = sizeOf(look)

        return WidgetData.from(
            PreferenceStorage(ctx),
            Place(id = 1, name = "", region = region.id, group = group),
            region,
            language,
            now,
            looks = WidgetLooks().with(size, size.looks.indexOf(look)),
        )
    }

    private fun sizeOf(look: WidgetLook) = WidgetSizeClass.entries.first { look in it.looks }

    private fun state(look: WidgetLook): LookState? = state(data(look), look)

    private fun state(data: WidgetData, look: WidgetLook): LookState? {
        val size = sizeOf(look)

        return LookState.create(ctx, data, size.previewWidthDp, size.previewHeightDp)
    }

    private companion object {
        val DAY = LocalDate(2026, 11, 4)
        val MORNING = LocalDateTime(2026, 11, 4, 13, 10)
        val AFTERNOON = LocalDateTime(2026, 11, 4, 15, 0)

        /** The countdown's text range per look, upstream's autosize min and max. */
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
