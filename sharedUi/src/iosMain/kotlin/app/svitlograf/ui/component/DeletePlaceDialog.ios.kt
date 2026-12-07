package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.uikit.LocalUIViewController
import app.svitlograf.model.Place
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.cancel
import app.svitlograf.sharedui.resources.delete
import app.svitlograf.sharedui.resources.delete_place_confirm
import app.svitlograf.ui.label
import org.jetbrains.compose.resources.stringResource
import platform.UIKit.UIAlertAction
import platform.UIKit.UIAlertActionStyleCancel
import platform.UIKit.UIAlertActionStyleDestructive
import platform.UIKit.UIAlertController
import platform.UIKit.UIAlertControllerStyleAlert

@Composable
actual fun DeletePlaceDialog(place: Place, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    val presenter = LocalUIViewController.current
    val message = stringResource(Res.string.delete_place_confirm, place.label())
    val cancelLabel = stringResource(Res.string.cancel)
    val deleteLabel = stringResource(Res.string.delete)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnConfirm by rememberUpdatedState(onConfirm)

    DisposableEffect(place.id) {
        val alert = UIAlertController.alertControllerWithTitle(
            title = null,
            message = message,
            preferredStyle = UIAlertControllerStyleAlert,
        )

        alert.addAction(
            UIAlertAction.actionWithTitle(cancelLabel, UIAlertActionStyleCancel) {
                currentOnDismiss()
            }
        )
        alert.addAction(
            UIAlertAction.actionWithTitle(deleteLabel, UIAlertActionStyleDestructive) {
                currentOnConfirm()
            }
        )
        presenter.presentViewController(alert, animated = true, completion = null)

        onDispose { alert.dismissViewControllerAnimated(true, completion = null) }
    }
}
