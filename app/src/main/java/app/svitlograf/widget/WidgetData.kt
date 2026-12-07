package app.svitlograf.widget

import android.content.Context
import android.os.SystemClock
import app.svitlograf.localization.AppLanguage
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.ChannelState
import app.svitlograf.model.DaySlots
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLooks
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.component.WidgetPreviewState
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus

/**
 * What one widget render shows, apart from its size: the address, its region's schedule, the
 * language and the clocks.
 */
class WidgetData(
    val place: Place?,
    /** The region of [place] from the saved feed; null before the first fetch. */
    val region: Region?,
    /** With several addresses the header names the one shown. */
    val manyPlaces: Boolean,
    /** When the feed was last fetched, epoch ms; 0 if never. */
    val fetchedAt: Long,
    /**
     * The language picked in the app. Background code can't rely on the per-app language being
     * applied to its context, so the widget is built in this one; [AppLanguage.SYSTEM] keeps the
     * context's own.
     */
    val language: AppLanguage,
    /** The address's SvitloBot channel state; null without one. */
    val channel: ChannelState?,
    val now: LocalDateTime = ScheduleCalculator.now(),
    /** [SystemClock.elapsedRealtime] at [now]; the countdown chronometer runs on it. */
    val elapsedNow: Long = SystemClock.elapsedRealtime(),
    /**
     * The widget picker's demo (`WidgetData.demo()`): no fetch time, and the pill names the next
     * switch without a live countdown, which would mean nothing there.
     */
    val demo: Boolean = false,
    /** The look chosen at each size; only Android 12+ draws looks. */
    val looks: WidgetLooks = WidgetLooks(),
) {
    companion object {
        /**
         * What the app's widget preview of [preview] shows, in [language] (the preview's own by
         * default: the application context may not follow the app's language below Android 13).
         */
        fun of(
            preview: WidgetPreviewState,
            language: AppLanguage = preview.language,
        ) = WidgetData(
            place = preview.place,
            region = preview.region,
            manyPlaces = preview.manyPlaces,
            fetchedAt = preview.fetchedAt,
            language = language,
            channel = preview.channel,
            now = preview.now,
            // The preview was built at preview.now and may be composed later, e.g. a pager page
            // scrolled to: its countdown must still run to the switch, not from this moment.
            elapsedNow = SystemClock.elapsedRealtime() -
                ScheduleCalculator.millisBetween(preview.now, ScheduleCalculator.now()),
            looks = preview.looks,
        )

        fun from(
            prefs: PreferenceStorage,
            place: Place?,
            region: Region?,
            language: AppLanguage,
            now: LocalDateTime = ScheduleCalculator.now(),
            looks: WidgetLooks = prefs.widgets.looks(),
        ) = WidgetData(
            place,
            region,
            manyPlaces = prefs.places.size > 1,
            fetchedAt = prefs.fetchedAt,
            language = language,
            channel = place?.channel?.let(prefs::channelState),
            now = now,
            looks = looks,
        )

        /** What the placed widget [widgetId] shows now, from the saved settings and feed. */
        fun load(ctx: Context, widgetId: Int): WidgetData {
            val prefs = PreferenceStorage(ctx)
            val place = prefs.placeForWidget(widgetId)
            val region = FeedStorage(ctx).load()?.region(place?.region)

            // A widget from a picker preset takes the preset's look the first time it loads.
            WidgetPreset.seed(ctx, prefs, widgetId)

            return from(
                prefs,
                place,
                region,
                LanguageManager.selected(ctx),
                looks = prefs.widgets.looks(widgetId),
            )
        }

        /**
         * What the widget picker shows in [language]: power on at 10:00 [today], group 2.1 off
         * 14:00–18:00, then 06:00–10:00 and 18:00–22:00 tomorrow. Reads no storage.
         */
        fun demo(
            language: AppLanguage,
            today: LocalDate = ScheduleCalculator.now().date,
            looks: WidgetLooks = WidgetLooks(),
        ): WidgetData {
            val now = today.atTime(DEMO_HOUR, 0)
            val region = Region(
                id = DEMO_REGION,
                nameUk = "",
                nameEn = "",
                emergency = false,
                groups = mapOf(
                    DEMO_GROUP to listOf(
                        demoDay(today, DEMO_TODAY_OUTAGES),
                        demoDay(today.plus(1, DateTimeUnit.DAY), DEMO_TOMORROW_OUTAGES),
                    ),
                ),
            )

            return WidgetData(
                place = Place(id = 1, name = "", region = region.id, group = DEMO_GROUP),
                region = region,
                manyPlaces = false,
                fetchedAt = ScheduleCalculator.epochMillis(now),
                language = language,
                channel = null,
                now = now,
                demo = true,
                looks = looks,
            )
        }

        /**
         * What the picker's generated previews show for [preset] (null: the base widget): the
         * selected address's schedule, or the demo when no address has one yet. A preset's look
         * replaces the app's at its size.
         */
        fun forPicker(ctx: Context, preset: WidgetPreset?): WidgetData {
            val prefs = PreferenceStorage(ctx)
            val language = LanguageManager.selected(ctx)
            val place = prefs.place(prefs.selectedPlace)
            val region = FeedStorage(ctx).load()?.region(place?.region)
            val looks = prefs.widgets.looks().let { appLooks ->
                preset?.let { appLooks.with(it.sizeClass, it.lookIndex) } ?: appLooks
            }

            return if (place != null && place.configured && region != null) {
                from(prefs, place, region, language, looks = looks)
            } else {
                demo(language, looks = looks)
            }
        }

        private const val DEMO_REGION = "demo"
        private const val DEMO_GROUP = "2.1"
        private const val DEMO_HOUR = 10

        /** The demo's outages today and tomorrow, as half-hour slot ranges. */
        private val DEMO_TODAY_OUTAGES = listOf(28 until 36)
        private val DEMO_TOMORROW_OUTAGES = listOf(12 until 20, 36 until 44)

        private fun demoDay(date: LocalDate, outages: List<IntRange>) =
            DaySlots(date, BooleanArray(DaySlots.SLOTS) { slot -> outages.any { slot in it } })
    }

    /** A schedule can be shown: the region is known and the address has a group. */
    val configured: Boolean
        get() = region != null && place?.group != null
}
