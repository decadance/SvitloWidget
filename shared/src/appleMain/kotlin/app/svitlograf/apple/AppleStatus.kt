package app.svitlograf.apple

import app.svitlograf.model.Place
import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.ui.status.StatusInput
import app.svitlograf.ui.status.StatusState
import app.svitlograf.ui.status.StatusTimeline

/** What the iOS status views (the app card and the widget) show, from the App Group storage. */
object AppleStatus {
    val selectedPlaceId: Int get() = AppGroup.prefs.selectedPlace

    fun places(): List<Place> = AppGroup.prefs.places

    /** The state of [placeId] at [nowMs]; zero or less is the selected address. */
    fun current(placeId: Int, nowMs: Long): StatusState =
        StatusState.create(input(placeId, nowMs))

    /** One state per moment the look changes, from [nowMs] on, for a widget's timeline. */
    fun timeline(placeId: Int, nowMs: Long): List<StatusState> {
        val input = input(placeId, nowMs)

        return StatusTimeline.moments(input).map { StatusState.create(input.at(it)) }
    }

    private fun input(placeId: Int, nowMs: Long): StatusInput =
        StatusInput.load(
            AppGroup.prefs,
            AppGroup.feedStorage,
            placeId,
            ScheduleCalculator.fromEpochMillis(nowMs),
        )
}
