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

/** Asks whether to delete the [place]. */
@Composable
expect fun DeletePlaceDialog(place: Place, onDismiss: () -> Unit, onConfirm: () -> Unit)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun DeletePlaceDialogNamedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            DeletePlaceDialog(PreviewFakes.workPlace, onDismiss = {}, onConfirm = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun DeletePlaceDialogUnnamedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            DeletePlaceDialog(PreviewFakes.unnamedPlace, onDismiss = {}, onConfirm = {})
        }
    }
}
