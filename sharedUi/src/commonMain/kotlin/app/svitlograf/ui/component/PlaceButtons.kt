package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.Place
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * "Add widget" and, when [showDelete], "Delete place" side by side at half width each.
 * Deleting asks to confirm first; [onDelete] runs only after the user agrees to delete the [place].
 */
@Composable
fun PlaceButtons(place: Place, showDelete: Boolean, onAddWidget: () -> Unit, onDelete: () -> Unit) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    PlaceButtonRow(showDelete, onAddWidget, onDeleteClick = { confirmDelete = true })

    if (confirmDelete) {
        DeletePlaceDialog(
            place,
            onDismiss = { confirmDelete = false },
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
        )
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceButtonsWithDeletePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceButtons(
                PreviewFakes.workPlace,
                showDelete = true,
                onAddWidget = {},
                onDelete = {}
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceButtonsAddOnlyPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceButtons(
                PreviewFakes.workPlace,
                showDelete = false,
                onAddWidget = {},
                onDelete = {}
            )
        }
    }
}
