package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.preview.PlaceEditorFakes
import app.svitlograf.ui.theme.SvitlografTheme

/** The selected address: chips to switch it, its widget preview, its settings and its buttons. */
@Composable
fun PlaceEditor(state: PlaceEditorState, actions: PlaceEditorActions) {
    var focusName by remember { mutableStateOf(false) }

    PlaceChips(
        places = state.places,
        selectedId = state.place.id,
        canAdd = state.canAdd,
        onSelect = actions::selectPlace,
        onAdd = {
            actions.addPlace()
            focusName = true
        }
    )

    WidgetPreviewBox(state.widget, state.syncing, Modifier.padding(top = 12.dp))

    PlaceSection(
        state = state.section,
        actions = actions,
        focusName = focusName,
        onFocusHandled = { focusName = false })

    PlaceButtons(
        place = state.place,
        showDelete = state.showDelete,
        onAddWidget = actions::addWidget,
        onDelete = { actions.deletePlace(state.place.id) }
    )
}

@Preview(name = "Light", heightDp = 1200)
@Preview(name = "Dark", heightDp = 1200, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceEditorSinglePlacePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceEditor(PlaceEditorFakes.singlePlace, PlaceEditorFakes.actions)
        }
    }
}

@Preview(name = "Light", heightDp = 1200)
@Preview(name = "Dark", heightDp = 1200, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceEditorManyPlacesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceEditor(PlaceEditorFakes.manyPlaces, PlaceEditorFakes.actions)
        }
    }
}
