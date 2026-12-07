package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import app.svitlograf.ui.island.NativeIsland
import app.svitlograf.ui.island.ToggleRowSpec
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun SwitchRow(
    title: StringResource,
    subtitle: StringResource,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val spec = ToggleRowSpec(
        title = stringResource(title),
        subtitle = stringResource(subtitle),
        checked = checked,
        onChange = onCheckedChange,
    )

    NativeIsland(spec, make = { components, sizing -> components.toggleRow(spec, sizing) })
}
