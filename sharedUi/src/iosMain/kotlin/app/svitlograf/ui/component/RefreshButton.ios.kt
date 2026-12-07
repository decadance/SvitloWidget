package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.refresh_now
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun RefreshButton(onClick: () -> Unit, modifier: Modifier) {
    val refresh = ButtonItem(
        label = stringResource(Res.string.refresh_now),
        role = ButtonRole.Filled,
        symbol = "arrow.clockwise",
        onClick = onClick,
    )
    val spec = ButtonRowSpec(listOf(refresh), ButtonRowLayout.Fill)

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.buttonRow(spec, sizing) },
        modifier = modifier,
    )
}
