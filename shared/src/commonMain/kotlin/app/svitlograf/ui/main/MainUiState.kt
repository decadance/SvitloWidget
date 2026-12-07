package app.svitlograf.ui.main

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Place
import app.svitlograf.model.Region
import app.svitlograf.model.Release
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.component.ChannelSectionState
import app.svitlograf.ui.component.LiveDebugState
import app.svitlograf.ui.component.PlaceEditorState
import app.svitlograf.ui.component.PlaceSectionState
import app.svitlograf.ui.component.WidgetPreviewState
import app.svitlograf.ui.system.AppPermission

data class MainUiState(
    // Addresses
    val places: List<Place> = emptyList(),
    /** The selected address. */
    val place: Place = Place(1, "", null, null),
    /** feed?.regions, unsorted. */
    val regions: List<Region> = emptyList(),
    /** The selected address's region. */
    val region: Region? = null,
    val hasFeed: Boolean = false,

    // Settings
    /** Reminder lead times the user can pick, minutes. */
    val reminderChoices: List<Int> = emptyList(),
    /** Reminder lead time, one of [reminderChoices]. */
    val reminderMinutes: Int = 0,
    /** The languages the user can pick, in picker order. */
    val languages: List<AppLanguage> = emptyList(),
    val language: AppLanguage = AppLanguage.SYSTEM,

    /** The permissions the app still lacks, in the order their buttons appear. */
    val missingPermissions: List<AppPermission> = emptyList(),

    // App updates
    val update: Release? = null,
    val downloading: Boolean = false,
    /** Download progress, percent. */
    val progress: Int = 0,
    val updatesEnabled: Boolean = false,
    val appVersion: String = "",

    // Sync
    /** When the schedule was last fetched, Kyiv time, "01.11 14:26"; null if never. */
    val fetchedAt: String? = null,
    val lastError: String? = null,

    // SvitloBot
    /** The selected address's SvitloBot channel segment. */
    val channel: ChannelSectionState = ChannelSectionState.NONE,

    // Live countdown
    /** The live countdown can be switched on here (not on every platform). */
    val showLiveCountdown: Boolean = false,
    val liveCountdown: Boolean = false,
    /** The debug card's state; null hides the card. */
    val debug: LiveDebugState? = null,

    // Widget preview
    /** The widget look chooser is offered (Android 12+). */
    val showLooks: Boolean = false,
    /** The sizes the look picker offers, in order. */
    val lookSizes: List<WidgetSizeClass> = WidgetSizeClass.entries,
    /** A sync is running; the preview shows a loading indicator. */
    val syncing: Boolean = false,
    /** The selected address's widget as the home screen shows it; replaced on every refresh. */
    val widget: WidgetPreviewState = WidgetPreviewState(
        place = null,
        region = null,
        manyPlaces = false,
        fetchedAt = 0,
        language = AppLanguage.SYSTEM,
        channel = null,
    ),
) {
    /** The user follows several addresses. */
    val manyPlaces: Boolean
        get() = places.size > 1

    val canAdd: Boolean
        get() = places.size < Place.MAX

    /** The selected address's settings. */
    val placeSection: PlaceSectionState
        get() = PlaceSectionState(
            place = place,
            showPlaceName = manyPlaces,
            regions = regions,
            region = region,
            hasFeed = hasFeed,
            channel = channel,
        )

    /** The addresses, the selected one's widget and its settings. */
    val placeEditor: PlaceEditorState
        get() = PlaceEditorState(
            places = places,
            canAdd = canAdd,
            showDelete = manyPlaces,
            widget = widget,
            section = placeSection,
            syncing = syncing,
        )

    val needsNotificationPermission: Boolean
        get() = AppPermission.NOTIFICATIONS in missingPermissions
}
