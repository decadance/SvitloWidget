package app.svitlograf.ui.preview

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.ChannelState
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLooks
import app.svitlograf.ui.preview.PreviewFakes.day
import app.svitlograf.ui.preview.PreviewFakes.now
import app.svitlograf.ui.preview.PreviewFakes.tomorrow
import app.svitlograf.widget.WidgetData
import java.util.concurrent.TimeUnit
import kotlinx.datetime.atTime

/** What the widget previews render: a home address with today's and tomorrow's outages. */
object WidgetDataFakes {
    /** How long ago the fakes' schedule was fetched, minutes. */
    private const val FETCHED_MINUTES_AGO = 12L

    /** Group 2.1 only; off 08:00–12:00 and 16:00–20:00 today, 06:00–10:00 tomorrow. */
    val region: Region = PreviewFakes.odesaRegion(
        groups = mapOf(
            "2.1" to listOf(
                day(now.date, 16 until 24, 32 until 40),
                day(tomorrow, 12 until 20),
            ),
        ),
    )

    val configured = home(region)

    /** [configured] with its channel saying "power on" since 12:01, as scheduled. */
    val actual = home(region, PreviewFakes.channelState)

    /** [configured] with its channel saying "power off" since 13:50, against the schedule. */
    val actualMismatch = home(
        region = region,
        channel = PreviewFakes.channelState.copy(
            on = false,
            since = now.date.atTime(hour = 13, minute = 50),
        ),
    )

    /** [configured] with a channel read two hours ago: too old to show as current. */
    val actualStale = home(
        region = region,
        channel = PreviewFakes.channelState.copy(
            checkedAt = PreviewFakes.fetchedAtMillis - TimeUnit.HOURS.toMillis(2),
        ),
    )

    /** Off now (12:00–16:00), then four more outages today and tomorrow. */
    val outageNow = home(
        region = PreviewFakes.odesaRegion(
            groups = mapOf(
                "2.1" to listOf(
                    day(now.date, 24 until 32, 40 until 44),
                    day(tomorrow, 4 until 12, 20 until 28, 36 until 44),
                ),
            ),
        ),
    )

    /** One more outage today (16:00–20:00); tomorrow's schedule isn't published yet. */
    val tomorrowUnknown = home(
        region = PreviewFakes.odesaRegion(
            groups = mapOf("2.1" to listOf(day(now.date, 32 until 40))),
        ),
    )

    /** [configured] while the region runs emergency outages instead of its schedule. */
    val emergency = home(
        region = Region(
            id = region.id,
            nameUk = region.nameUk,
            nameEn = region.nameEn,
            emergency = true,
            groups = region.groups,
        ),
    )

    val notSet = WidgetData(
        place = PreviewFakes.notSetPlace,
        region = null,
        manyPlaces = false,
        fetchedAt = 0,
        language = AppLanguage.SYSTEM,
        channel = null,
        now = now,
    )

    /** [data] with its widget showing [looks]. */
    fun withLooks(data: WidgetData, looks: WidgetLooks) = WidgetData(
        place = data.place,
        region = data.region,
        manyPlaces = data.manyPlaces,
        fetchedAt = data.fetchedAt,
        language = data.language,
        channel = data.channel,
        now = data.now,
        elapsedNow = data.elapsedNow,
        demo = data.demo,
        looks = looks,
    )

    /** The home address in [region], fetched [FETCHED_MINUTES_AGO] minutes ago. */
    private fun home(region: Region, channel: ChannelState? = null) = WidgetData(
        place = PreviewFakes.homePlace,
        region = region,
        manyPlaces = false,
        fetchedAt = PreviewFakes.fetchedAtMillis - TimeUnit.MINUTES.toMillis(FETCHED_MINUTES_AGO),
        language = AppLanguage.SYSTEM,
        channel = channel,
        now = now,
    )
}
