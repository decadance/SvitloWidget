package app.svitlograf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class LiveTest {
    private val odesa = Parser.parse(javaClass.getResource("/sample.json")!!.readText()).region("odeska-oblast")!!
    private val ivs = Logic.intervals(odesa.days("2.1"))
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 11, 4, h, m)

    @Test fun nothingFarFromOutage() {
        assertNull(Live.phase(ivs, at(12, 0), 15))
    }

    @Test fun beforeWithinReminderWindow() {
        val p = Live.phase(ivs, at(13, 46), 15)
        assertTrue(p is Live.Phase.Before)
        assertEquals(at(14, 0), p!!.iv.start)
        assertNull(Live.phase(ivs, at(13, 44), 15))
    }

    @Test fun duringOutageUntilEnd() {
        val p = Live.phase(ivs, at(14, 0), 15)
        assertTrue(p is Live.Phase.During)
        assertEquals(at(18, 0), p!!.iv.end)
        assertTrue(Live.phase(ivs, at(17, 59), 15) is Live.Phase.During)
        assertNull(Live.phase(ivs, at(18, 0), 15))
    }
}
