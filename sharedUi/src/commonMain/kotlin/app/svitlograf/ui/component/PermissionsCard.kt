package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.section_permissions
import app.svitlograf.ui.permissionsHint
import app.svitlograf.ui.system.AppPermission
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * Explains why the app needs more permissions, with a button per missing one in [permissions];
 * [onAllow] gets the permission whose button was tapped.
 */
@Composable
fun PermissionsCard(permissions: List<AppPermission>, onAllow: (AppPermission) -> Unit) {
    val colors = MaterialTheme.colorScheme

    SegCard(color = colors.tertiaryContainer, modifier = Modifier.padding(top = 24.dp)) {
        Text(
            stringResource(Res.string.section_permissions),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onTertiaryContainer,
        )

        Text(
            stringResource(permissionsHint),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onTertiaryContainer,
            modifier = Modifier.padding(top = 2.dp),
        )

        PermissionButtons(permissions, onAllow)
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PermissionsCardAllPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PermissionsCard(AppPermission.entries, onAllow = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun PermissionsCardSinglePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            PermissionsCard(AppPermission.entries.take(1), onAllow = {})
        }
    }
}
