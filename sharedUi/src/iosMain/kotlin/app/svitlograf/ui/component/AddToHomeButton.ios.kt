package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.looks_add
import app.svitlograf.sharedui.resources.looks_add_lock
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun AddToHomeButton(size: WidgetSizeClass, onClick: () -> Unit, modifier: Modifier) {
    val lockScreen = size == WidgetSizeClass.S11 || size == WidgetSizeClass.S21
    val label = if (lockScreen) Res.string.looks_add_lock else Res.string.looks_add
    val add = ButtonItem(
        label = stringResource(label),
        role = ButtonRole.Filled,
        symbol = "plus",
        onClick = onClick,
    )
    val spec = ButtonRowSpec(listOf(add), ButtonRowLayout.Fill)

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.buttonRow(spec, sizing) },
        modifier = modifier,
    )
}
