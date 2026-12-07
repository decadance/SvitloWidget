package app.svitlograf.ui.preview

import app.svitlograf.ui.component.PlaceEditorActions

/** The place editor's preview states, taken from the main screen's, and its no-op actions. */
object PlaceEditorFakes {
    val actions = object : PlaceEditorActions {}

    /** One unnamed address: no delete button, no place name over its settings. */
    val singlePlace = MainScreenFakes.singlePlace.placeEditor

    /** A second address added and selected. */
    val manyPlaces = MainScreenFakes.manyPlaces.placeEditor
}
