package app.svitlograf.ui.component

/**
 * What the place editor can do: switch, add and delete addresses, pin a widget and edit the
 * selected one; every member is a no-op by default.
 */
interface PlaceEditorActions : PlaceSectionActions {
    fun selectPlace(placeId: Int) {}
    fun addPlace() {}
    fun addWidget() {}
    fun deletePlace(placeId: Int) {}
}
