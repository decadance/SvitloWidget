package app.svitlograf.ui.component

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import app.svitlograf.model.Place
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.cancel
import app.svitlograf.sharedui.resources.delete
import app.svitlograf.sharedui.resources.delete_place_confirm
import app.svitlograf.ui.label
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun DeletePlaceDialog(place: Place, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(stringResource(Res.string.delete_place_confirm, place.label())) },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.delete)) }
        },
    )
}
