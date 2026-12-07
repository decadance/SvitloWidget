package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.system.AppPermission
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * A button per missing permission in [permissions], stacked; [onAllow] gets the permission whose
 * button was tapped. Meant for the tertiary container of the permissions card.
 */
@Composable
expect fun PermissionButtons(permissions: List<AppPermission>, onAllow: (AppPermission) -> Unit)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PermissionButtonsAllPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PermissionButtons(AppPermission.entries, onAllow = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PermissionButtonsSinglePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PermissionButtons(AppPermission.entries.take(1), onAllow = {})
        }
    }
}
