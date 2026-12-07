package app.svitlograf.ui.main

import app.svitlograf.ScheduleFixtures
import app.svitlograf.ScheduleFixtures.TODAY
import app.svitlograf.ScheduleFixtures.day
import app.svitlograf.model.Power
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime

class AppShortcutPlanTest {
    private val feed = ScheduleFixtures.feed(listOf(day(TODAY, 28..35)))

    @Test fun anUnconfiguredAddressIsSkipped() {
        val places = listOf(
            ScheduleFixtures.home(id = 1, group = null),
            ScheduleFixtures.home(id = 2),
        )

        val addresses = AppShortcutPlan.addresses(places, feed, at(10))

        assertEquals(listOf(2), addresses.map { it.place.id })
    }

    @Test fun twoAddressesFitInFourSlots() {
        val places = (1..3).map { ScheduleFixtures.home(id = it) }

        val addresses = AppShortcutPlan.addresses(places, feed, at(10))

        assertEquals(listOf(1, 2), addresses.map { it.place.id })
    }

    @Test fun anAddressAlwaysGetsASlot() {
        val places = listOf(ScheduleFixtures.home(id = 1), ScheduleFixtures.home(id = 2))

        assertEquals(1, AppShortcutPlan.addresses(places, feed, at(10), slots = 2).size)
    }

    @Test fun anAddressHasItsPowerAndTheNextSwitch() {
        val places = listOf(ScheduleFixtures.home())

        val before = AppShortcutPlan.addresses(places, feed, at(10)).single()
        val during = AppShortcutPlan.addresses(places, feed, at(15)).single()

        assertEquals(Power.ON, before.power)
        assertEquals("14:00", before.until)
        assertEquals(Power.OFF, during.power)
        assertEquals("18:00", during.until)
    }

    @Test fun withoutASwitchThereIsNoUntil() {
        val quiet = ScheduleFixtures.feed(listOf(day(TODAY)))

        val address = AppShortcutPlan
            .addresses(listOf(ScheduleFixtures.home()), quiet, at(10))
            .single()

        assertEquals(Power.ON, address.power)
        assertNull(address.until)
    }

    private fun at(hour: Int): LocalDateTime = TODAY.atTime(hour, 0)
}
