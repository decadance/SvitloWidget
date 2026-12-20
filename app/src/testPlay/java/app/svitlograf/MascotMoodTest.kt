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
    @Test fun justLostPower() = assertEquals(Mood.SAD, mood(power = Power.OFF, since = noon.minusMinutes(5)))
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
        assertEquals(Mood.CALM, mood(off = 480))
        assertEquals(Mood.CALM, mood(off = 780))
        assertEquals(Mood.CALM, mood(off = 780, next = null))
    }

    @Test fun countdownBoundaries() {
        assertEquals(Mood.CHEERFUL, mood(next = noon.plusMinutes(181)))
        assertEquals(Mood.CALM, mood(next = noon.plusHours(1)))
        assertEquals(Mood.THOUGHTFUL, mood(next = noon.plusMinutes(59)))
        assertEquals(Mood.THOUGHTFUL, mood(next = noon.plusMinutes(30)))
        assertEquals(Mood.ALERT, mood(next = noon.plusMinutes(29)))
        assertEquals(Mood.JOY, mood(since = noon.minusMinutes(10)))
        assertEquals(Mood.CANDLE, mood(Power.OFF, since = noon.minusMinutes(11)))
        assertEquals(Mood.HOPEFUL, mood(Power.OFF, next = noon.plusMinutes(30)))
        assertEquals(Mood.CANDLE, mood(Power.OFF, next = null))
        assertEquals(Mood.CANDLE, mood(Power.OFF, next = noon.minusMinutes(1)))
        assertEquals(Mood.CANDLE, MascotView.moodFor(true, Power.OFF, noon, null, noon.plusMinutes(5), 0, Deviation.OFF_UNPLANNED))
    }

    @Test fun reactionsRespectTouchAndState() {
        val idle = IdleReactions(kotlin.random.Random(8))
        idle.update(10f, Mood.ALERT, true, false)
        assertEquals(MascotReaction.TIMER, idle.active)
        idle.update(10.2f, Mood.ALERT, false, false)
        assertEquals(null, idle.active)
        idle.update(50f, Mood.SLEEP, false, false)
        assertEquals(true, idle.active in listOf(MascotReaction.YAWN, MascotReaction.STRETCH))
        idle.update(50.2f, Mood.SLEEP, false, true)
        assertEquals(null, idle.active)
        for (effect in MascotReaction.entries) {
            val p = RigParams()
            effect.applyTo(p, 0f)
            effect.applyTo(p, 1f)
            assertEquals(1f, p.eyeOpenL)
            assertEquals(0f, p.bodyY)
        }
    }

    @Test fun mascotIsNotSadWhenPowerCameBackEarly() {
        val noon = LocalDateTime.of(2026, 12, 12, 13, 0)
        val mood = MascotView.moodFor(true, Power.ON, noon, noon.minusHours(1), null, 14 * 60, Deviation.ON_UNPLANNED)
        assertEquals(MascotView.Mood.CALM, mood)
        assertEquals(MascotView.Mood.JOY, MascotView.moodFor(true, Power.ON, noon, noon.minusMinutes(3), null, 14 * 60, Deviation.ON_UNPLANNED))
        assertEquals(MascotView.Mood.CANDLE, MascotView.moodFor(true, Power.OFF, noon, null, null, 0, Deviation.OFF_UNPLANNED))
    }
}
