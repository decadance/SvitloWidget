package app.svitlograf

import app.svitlograf.MascotView.Mood
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime

class MascotMoodTest {
    private val noon = LocalDateTime.of(2026, 12, 11, 12, 0)
    private fun mood(power: Power = Power.ON, now: LocalDateTime = noon, since: LocalDateTime? = noon.minusHours(2), next: LocalDateTime? = noon.plusHours(3), off: Int = 240, configured: Boolean = true) =
        MascotView.moodFor(configured, power, now, since, next, off)

    @Test fun unknownIsConfused() {
        assertEquals(Mood.CONFUSED, mood(configured = false))
        assertEquals(Mood.CONFUSED, mood(power = Power.UNKNOWN))
    }
    @Test fun powerBackIsJoy() = assertEquals(Mood.JOY, mood(since = noon.minusMinutes(5)))
    @Test fun offHoldsCandle() = assertEquals(Mood.CANDLE, mood(power = Power.OFF, since = noon.minusMinutes(5)))
    @Test fun soonOffIsAlert() = assertEquals(Mood.ALERT, mood(next = noon.plusMinutes(25)))
    @Test fun quietNightSleeps() {
        val night = LocalDateTime.of(2026, 12, 11, 23, 30)
        assertEquals(Mood.SLEEP, mood(now = night, since = night.minusHours(3), next = night.plusHours(9)))
        assertEquals(Mood.SLEEP, mood(now = night, since = night.minusHours(3), next = null))
        assertEquals(Mood.CALM, mood(now = night, since = night.minusHours(3), next = night.plusHours(2)))
    }
    @Test fun dayLoad() {
        assertEquals(Mood.RADIANT, mood(off = 0, next = null))
        assertEquals(Mood.CALM, mood(off = 360))
        assertEquals(Mood.SAD, mood(off = 480))
        assertEquals(Mood.CANDLE, mood(off = 780))
    }

    @Test fun mascotIsNotSadWhenPowerCameBackEarly() {
        val noon = LocalDateTime.of(2026, 12, 12, 13, 0)
        // 14 h of scheduled outages would be CANDLE; power back by fact: calm instead.
        val mood = MascotView.moodFor(true, Power.ON, noon, noon.minusHours(1), null, 14 * 60, Deviation.ON_UNPLANNED)
        assertEquals(MascotView.Mood.CALM, mood)
        assertEquals(MascotView.Mood.JOY, MascotView.moodFor(true, Power.ON, noon, noon.minusMinutes(3), null, 14 * 60, Deviation.ON_UNPLANNED))
        assertEquals(MascotView.Mood.CANDLE, MascotView.moodFor(true, Power.OFF, noon, null, null, 0, Deviation.OFF_UNPLANNED))
    }
}
