package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import app.svitlograf.ui.label
import app.svitlograf.ui.system.AppPermission
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PermissionButtons(permissions: List<AppPermission>, onAllow: (AppPermission) -> Unit) {
    val spec = ButtonRowSpec(
        items = permissions.map { permission ->
            ButtonItem(
                label = stringResource(permission.label),
                role = ButtonRole.Attention,
                onClick = { onAllow(permission) },
            )
        },
        layout = ButtonRowLayout.Stack,
    )

    NativeIsland(spec, make = { components, sizing -> components.buttonRow(spec, sizing) })
}
