package app.svitlograf

import app.svitlograf.model.DaySlots
import app.svitlograf.model.Feed
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.storage.FeedFile
import app.svitlograf.storage.FeedStorage
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Small feeds and places for the tests: Odesa Oblast, group 2.1, from 4 November 2026. */
object ScheduleFixtures {
    const val REGION = "odeska-oblast"
    const val GROUP = "2.1"

    val TODAY = LocalDate(2026, 11, 4)
    val TOMORROW = TODAY.plus(1, DateTimeUnit.DAY)
    val DAY_AFTER = TODAY.plus(2, DateTimeUnit.DAY)

    /** A day with no power in the half-hour slots of each of [outages]. */
    fun day(date: LocalDate, vararg outages: IntRange): DaySlots =
        DaySlots(date, BooleanArray(DaySlots.SLOTS) { slot -> outages.any { slot in it } })

    fun region(
        days: List<DaySlots>,
        group: String = GROUP,
        emergency: Boolean = false,
    ) = Region(
        id = REGION,
        nameUk = "Одеська область",
        nameEn = "Odesa Oblast",
        emergency = emergency,
        groups = mapOf(group to days),
    )

    fun feed(days: List<DaySlots>, group: String = GROUP, emergency: Boolean = false) =
        Feed(listOf(region(days, group, emergency)))

    fun home(id: Int = 1, group: String? = GROUP) =
        Place(id = id, name = "Home", region = REGION, group = group)

    /** A feed storage that holds [feed] in memory. */
    fun storageWith(feed: Feed): FeedStorage =
        FeedStorage(MemoryFeedFile()).also { it.save(body = "{}", feed = feed) }

    /** Every write gets a stamp of its own: the parse cache is shared by all storages. */
    private class MemoryFeedFile : FeedFile {
        private var text: String? = null
        private var stamp = 0L

        override fun exists(): Boolean = text != null

        override fun stamp(): Long = stamp

        override fun read(): String = checkNotNull(text)

        override fun write(text: String) {
            this.text = text
            stamp = ++writes
        }

        private companion object {
            var writes = 0L
        }
    }
}
