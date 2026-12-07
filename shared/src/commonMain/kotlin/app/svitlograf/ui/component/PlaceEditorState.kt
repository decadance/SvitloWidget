package app.svitlograf.ui.component

import app.svitlograf.model.Place

/** The addresses to switch between and the selected one: its widget and its settings. */
data class PlaceEditorState(
    val places: List<Place>,
    val canAdd: Boolean,
    /** Offers to delete the selected address; false when it is the only one. */
    val showDelete: Boolean,
    /** The selected address's widget as the home screen shows it. */
    val widget: WidgetPreviewState,
    /** The selected address's settings. */
    val section: PlaceSectionState,
    /** A sync is running: the preview shows a loading indicator. */
    val syncing: Boolean = false,
) {
    /** The selected address. */
    val place: Place
        get() = section.place
}
