package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * "Add widget" and, when [showDelete], "Delete place" side by side at half width each.
 * [onDeleteClick] only asks to delete; the confirmation belongs to the caller.
 */
@Composable
expect fun PlaceButtonRow(showDelete: Boolean, onAddWidget: () -> Unit, onDeleteClick: () -> Unit)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceButtonRowWithDeletePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceButtonRow(showDelete = true, onAddWidget = {}, onDeleteClick = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PlaceButtonRowAddOnlyPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PlaceButtonRow(showDelete = false, onAddWidget = {}, onDeleteClick = {})
        }
    }
}
