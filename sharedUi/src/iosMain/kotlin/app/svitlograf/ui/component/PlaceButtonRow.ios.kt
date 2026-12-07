package app.svitlograf.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.add_widget
import app.svitlograf.sharedui.resources.delete_place
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PlaceButtonRow(
    showDelete: Boolean,
    onAddWidget: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val addLabel = stringResource(Res.string.add_widget)
    val deleteLabel = stringResource(Res.string.delete_place)
    val spec = ButtonRowSpec(
        items = buildList {
            add(ButtonItem(addLabel, ButtonRole.Tonal, symbol = "plus", onClick = onAddWidget))

            if (showDelete) {
                add(ButtonItem(deleteLabel, ButtonRole.Destructive, onClick = onDeleteClick))
            }
        },
        layout = ButtonRowLayout.Halves,
    )

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.buttonRow(spec, sizing) },
        modifier = Modifier.padding(top = 8.dp),
    )
}
