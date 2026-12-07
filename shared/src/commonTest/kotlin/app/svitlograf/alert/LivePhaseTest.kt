package app.svitlograf.alert

import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.model.Interval
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class LivePhaseTest {
    @Test fun farFromTheOutageThereIsNoPhase() {
        assertNull(LivePhase.of(listOf(afternoon), at(12), LEAD))
    }

    @Test fun insideTheLeadTimeCountsDownToTheStart() {
        val phase = LivePhase.of(listOf(afternoon), at(13, 46), LEAD)

        assertIs<LivePhase.Before>(phase)
        assertEquals(at(14), phase.target)
    }

    @Test fun justOutsideTheLeadTimeThereIsNoPhase() {
        assertNull(LivePhase.of(listOf(afternoon), at(13, 44), LEAD))
    }

    @Test fun duringTheOutageCountsDownToTheEnd() {
        val atStart = LivePhase.of(listOf(afternoon), at(14), LEAD)
        val atTheEnd = LivePhase.of(listOf(afternoon), at(17, 59), LEAD)

        assertIs<LivePhase.During>(atStart)
        assertIs<LivePhase.During>(atTheEnd)
        assertEquals(at(18), atStart.target)
    }

    @Test fun afterTheOutageThereIsNoPhase() {
        assertNull(LivePhase.of(listOf(afternoon), at(18), LEAD))
    }

    @Test fun anOutageUnderWayWinsOverTheNextOne() {
        val evening = Interval(at(18), at(20))

        val phase = LivePhase.of(listOf(afternoon, evening), at(17, 50), LEAD)

        assertIs<LivePhase.During>(phase)
    }

    @Test fun progressRunsFromTheLeadTimeToTheEndOfTheOutage() {
        val before = LivePhase.Before(afternoon).progress(at(13, 50), LEAD)

        assertEquals(LEAD, before.leadMinutes)
        assertEquals(OUTAGE_MINUTES, before.outageMinutes)
        assertEquals(5, before.elapsedMinutes)

        val during = LivePhase.During(afternoon).progress(at(15), LEAD)

        assertEquals(LEAD + 60, during.elapsedMinutes)
    }

    @Test fun progressStaysInsideTheTrack() {
        val early = LivePhase.Before(afternoon).progress(at(10), LEAD)
        val late = LivePhase.During(afternoon).progress(at(19), LEAD)

        assertEquals(0, early.elapsedMinutes)
        assertEquals(LEAD + OUTAGE_MINUTES, late.elapsedMinutes)
    }

    @Test fun progressKeepsAtLeastOneMinuteOfEachPart() {
        val progress = LivePhase.Before(Interval(at(14), at(14))).progress(at(14), leadMinutes = 0)

        assertEquals(1, progress.leadMinutes)
        assertEquals(1, progress.outageMinutes)
    }

    private val afternoon = Interval(at(14), at(18))

    private fun at(hour: Int, minute: Int = 0): LocalDateTime = TODAY.atTime(hour, minute)

    private companion object {
        const val LEAD = 15
        const val OUTAGE_MINUTES = 240
    }
}
