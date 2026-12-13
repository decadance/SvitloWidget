package app.svitlograf

import android.app.Notification
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

/** 11.12.2026, 23:05: Odesa 3.2 is off 22:00–24:00 and tomorrow isn't published. Power at midnight is unknown. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "uk")
class OpenEndTest {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    private val odesa = Parser.parse(javaClass.getResource("/feed_no_tomorrow.json")!!.readText()).region("odeska-oblast")!!
    private val now = LocalDateTime.of(2026, 12, 11, 23, 5)

    @Test fun outageIntoUnpublishedDayHasNoKnownEnd() {
        val last = Logic.intervals(odesa.days("3.2")).last()
        assertEquals(LocalDateTime.of(2026, 12, 11, 22, 0), last.start)
        assertTrue(last.open)
        assertNull(Snapshot.build(odesa, "3.2", now).nextChange)
    }

    @Test fun outageUpToAKnownMidnightIsClosed() {
        val off = BooleanArray(SLOTS) { it >= 44 }
        val days = listOf(DaySlots(LocalDate.of(2026, 12, 11), off), DaySlots(LocalDate.of(2026, 12, 12), BooleanArray(SLOTS)))
        assertFalse(Logic.intervals(days).single().open)
        assertTrue(Logic.intervals(days.take(1)).single().open)
    }

    @Test fun widgetListDoesNotPromisePowerAtMidnight() {
        val rows = Widget.upcomingRows(ctx, Snapshot.build(odesa, "3.2", now), now)
        val outage = rows.first { it.outage }
        assertEquals("з 22:00", outage.time)
        assertFalse(rows.any { "24:00" in it.time })
    }

    @Test fun liveCountdownDoesNotCountToMidnight() {
        val place = Place(id = 1, name = "Дім", region = "odeska-oblast", group = "3.2")
        val s = Schedules.followed(listOf(place)).single()
        val p = Live.phase(Logic.intervals(odesa.days("3.2")), now, 15)
        assertTrue(p is Live.Phase.During)
        val n = Live.build(ctx, s, p!!, now, 15, false).build()
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE).toString()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertFalse(title, "24:00" in title)
        assertFalse(text, "24:00" in text)
        assertEquals("Світла немає до кінця доби · завтра ще невідомо", title)
        assertFalse(n.extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER))
    }
}
