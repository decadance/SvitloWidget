package app.svitlograf

import app.svitlograf.alert.LivePhase
import app.svitlograf.schedule.FeedParser
import app.svitlograf.schedule.ScheduleCalculator
import kotlinx.datetime.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which phase the live countdown is in around Odesa's group 2.1 outage, 14:00–18:00 on 4 Nov. */
class LiveTest {
    @Test fun farBeforeTheOutageThereIsNothing() {
        assertNull(phase(12, 0))
    }

    @Test fun insideTheLeadTimeItCountsDownToTheStart() {
        val phase = phase(13, 46)

        assertTrue(phase is LivePhase.Before)
        assertEquals(LocalDateTime(2026, 11, 4, 14, 0), phase!!.target)
    }

    @Test fun justOutsideTheLeadTimeThereIsNothing() {
        assertNull(phase(13, 44))
    }

    @Test fun underwayItCountsDownToTheEnd() {
        for ((hour, minute) in listOf(14 to 0, 17 to 59)) {
            val phase = phase(hour, minute)

            assertTrue("$hour:$minute", phase is LivePhase.During)
            assertEquals(LocalDateTime(2026, 11, 4, 18, 0), phase!!.target)
        }
    }

    @Test fun afterTheOutageThereIsNothing() {
        assertNull(phase(18, 0))
    }

    private val outages = ScheduleCalculator.intervals(
        FeedParser
            .parse(javaClass.getResource("/sample.json")!!.readText())
            .region("odeska-oblast")!!
            .days("2.1")
            .take(1),
    )

    private fun phase(hour: Int, minute: Int) =
        LivePhase.of(outages, LocalDateTime(2026, 11, 4, hour, minute), leadMinutes = 15)
}
