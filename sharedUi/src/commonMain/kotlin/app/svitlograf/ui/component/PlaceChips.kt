package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.Place
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * A scrollable row with a chip per place, the selected one checked, and an "Add place" chip while
 * [canAdd].
 */
@Composable
expect fun PlaceChips(
    places: List<Place>,
    selectedId: Int,
    canAdd: Boolean,
    onSelect: (placeId: Int) -> Unit,
    onAdd: () -> Unit,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceChipsCanAddPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceChips(
                PreviewFakes.places,
                selectedId = PreviewFakes.workPlace.id,
                canAdd = true,
                onSelect = {},
                onAdd = {}
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceChipsFullPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceChips(
                PreviewFakes.fullPlaces,
                selectedId = PreviewFakes.unnamedPlace.id,
                canAdd = false,
                onSelect = {},
                onAdd = {}
            )
        }
    }
}
