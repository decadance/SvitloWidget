package app.svitlograf.ui.component

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.ChannelState
import app.svitlograf.model.Feed
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.ui.UiClock
import kotlinx.datetime.LocalDateTime

/**
 * What the selected address's widget preview shows; the platform renders it. Not a data class: a
 * new instance per refresh rebuilds the preview.
 */
class WidgetPreviewState(
    val place: Place?,
    val region: Region?,
    /** With several addresses the widget names the one it shows. */
    val manyPlaces: Boolean,
    /** When the feed was last fetched, epoch ms; 0 if never. */
    val fetchedAt: Long,
    val language: AppLanguage,
    /** The address's SvitloBot channel state, shown next to the status; null: no channel. */
    val channel: ChannelState?,
    val now: LocalDateTime = UiClock.now(),
    /** The look chosen at each size; only Android 12+ draws looks. */
    val looks: WidgetLooks = WidgetLooks(),
    /** The size class to draw at, for the look previews; null: the preview's own size. */
    val sizeClass: WidgetSizeClass? = null,
) {
    /** This preview at [size], showing [looks] (the same ones by default). */
    fun sized(size: WidgetSizeClass, looks: WidgetLooks = this.looks) = WidgetPreviewState(
        place = place,
        region = region,
        manyPlaces = manyPlaces,
        fetchedAt = fetchedAt,
        language = language,
        channel = channel,
        now = now,
        looks = looks,
        sizeClass = size,
    )

    companion object {
        /** The widget preview of [place]: its region from [feed], the app's looks. */
        fun of(
            place: Place,
            feed: Feed?,
            prefs: PreferenceStorage,
            language: AppLanguage,
            now: LocalDateTime = UiClock.now(),
        ) = WidgetPreviewState(
            place = place,
            region = feed?.region(place.region),
            manyPlaces = prefs.places.size > 1,
            fetchedAt = prefs.fetchedAt,
            language = language,
            channel = place.channel?.let(prefs::channelState),
            now = now,
            looks = prefs.widgets.looks(),
        )
    }
}
