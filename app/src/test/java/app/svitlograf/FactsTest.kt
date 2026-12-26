package app.svitlograf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class FactsTest {
    private val nowMs = 1_800_000_000_000L
    private val since = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMs), KYIV).minusHours(1)

    private fun fact(on: Boolean?, ageMin: Long = 5) =
        Svitlobot.State("ch", "Ch", nowMs - ageMin * 60_000, on, since, null, null, emptyList(), null)

    @Test fun readingTheSameOldEventDoesNotRenewIt() {
        fun at(event: LocalDateTime?) = Svitlobot.State("ch", "Ch", nowMs, true, event, null, null, emptyList(), null)
        assertNull(Facts.fresh(at(since.minusDays(7)), nowMs))
        assertNull(Facts.fresh(at(since.minusHours(23)), nowMs))
        assertNull(Facts.fresh(at(since.plusHours(2)), nowMs))
        assertNull(Facts.fresh(at(null), nowMs))
        assertEquals(true, Facts.fresh(at(since.minusHours(22)), nowMs))
        for (age in listOf(40L, 59L, 60L)) assertNull(Facts.fresh(fact(true, age), nowMs))
        val newer = Dtek.House("Аварія", since.plusMinutes(1), null, emptyList())
        assertEquals(Power.OFF, Facts.resolve(Power.ON, fact(true), newer, nowMs).power)
    }

    @Test fun onBySchedule_onByFact() {
        val a = Facts.resolve(Power.ON, fact(true), nowMs)
        assertEquals(Power.ON, a.power); assertEquals(Deviation.NONE, a.deviation); assertFalse(a.offSchedule)
    }

    @Test fun offBySchedule_offByFact() {
        val a = Facts.resolve(Power.OFF, fact(false), nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.NONE, a.deviation)
    }

    @Test fun offBySchedule_onByFact_isOnOffSchedule() {
        val a = Facts.resolve(Power.OFF, fact(true), nowMs)
        assertEquals(Power.ON, a.power); assertEquals(Power.OFF, a.scheduled)
        assertEquals(Deviation.ON_UNPLANNED, a.deviation); assertTrue(a.offSchedule)
        assertEquals(since, a.since)
    }

    @Test fun onBySchedule_offByFact_isOffOffSchedule() {
        val a = Facts.resolve(Power.ON, fact(false), nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.OFF_UNPLANNED, a.deviation)
    }

    @Test fun staleFactFallsBackToSchedule() {
        val a = Facts.resolve(Power.OFF, fact(true, ageMin = 41), nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.NONE, a.deviation); assertNull(a.since)
        // Just inside the limit it still counts.
        assertEquals(Deviation.ON_UNPLANNED, Facts.resolve(Power.OFF, fact(true, ageMin = 39), nowMs).deviation)
    }

    @Test fun missingOrUnknownFactFallsBackToSchedule() {
        assertEquals(Power.ON, Facts.resolve(Power.ON, null, nowMs).power)
        assertEquals(Deviation.NONE, Facts.resolve(Power.ON, fact(null), nowMs).deviation)
        // A check stamped in the future (clock change) is not trusted either.
        assertEquals(Deviation.NONE, Facts.resolve(Power.ON, fact(false, ageMin = -5), nowMs).deviation)
    }

    @Test fun unknownScheduleTakesTheFactWithoutDeviation() {
        val a = Facts.resolve(Power.UNKNOWN, fact(true), nowMs)
        assertEquals(Power.ON, a.power); assertEquals(Deviation.NONE, a.deviation)
    }

    private val emergency = Dtek.House("Аварійні ремонтні роботи", LocalDateTime.of(2026, 12, 14, 17, 14), LocalDateTime.of(2026, 12, 15, 5, 14), listOf("3.2"))

    @Test fun dtekOutage_turnsOnScheduleOff() {
        val a = Facts.resolve(Power.ON, null, emergency, nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.OFF_UNPLANNED, a.deviation)
        assertTrue(a.offSchedule); assertEquals(emergency.start, a.since)
    }

    @Test fun dtekOutage_duringScheduledOutage_staysOffWithNote() {
        val a = Facts.resolve(Power.OFF, null, emergency, nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.NONE, a.deviation); assertTrue(a.offSchedule)
    }

    @Test fun freshSvitlobotOn_winsOverDtekOutage() {
        val a = Facts.resolve(Power.OFF, fact(true), emergency, nowMs)
        assertEquals(Power.ON, a.power); assertEquals(emergency, a.outage); assertTrue(a.offSchedule)
    }

    @Test fun staleSvitlobotOn_doesNotBeatDtekOutage() {
        val a = Facts.resolve(Power.ON, fact(true, ageMin = 41), emergency, nowMs)
        assertEquals(Power.OFF, a.power)
    }

    @Test fun svitlobotOff_withDtekOutage_isOff() {
        val a = Facts.resolve(Power.ON, fact(false), emergency, nowMs)
        assertEquals(Power.OFF, a.power); assertEquals(Deviation.OFF_UNPLANNED, a.deviation)
    }
}
