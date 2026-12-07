package app.svitlograf.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.sb_check
import app.svitlograf.sharedui.resources.sb_map
import app.svitlograf.sharedui.resources.sb_remove
import app.svitlograf.ui.island.ButtonItem
import app.svitlograf.ui.island.ButtonRole
import app.svitlograf.ui.island.ButtonRowLayout
import app.svitlograf.ui.island.ButtonRowSpec
import app.svitlograf.ui.island.NativeIsland
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun ChannelButtons(
    canRemove: Boolean,
    onPickOnMap: () -> Unit,
    onCheck: () -> Unit,
    onRemove: () -> Unit,
) {
    val pickLabel = stringResource(Res.string.sb_map)
    val checkLabel = stringResource(Res.string.sb_check)
    val removeLabel = stringResource(Res.string.sb_remove)
    val spec = ButtonRowSpec(
        items = buildList {
            add(ButtonItem(pickLabel, ButtonRole.Tonal, onClick = onPickOnMap))
            add(ButtonItem(checkLabel, ButtonRole.Text, onClick = onCheck))

            if (canRemove) add(ButtonItem(removeLabel, ButtonRole.Destructive, onClick = onRemove))
        },
        layout = ButtonRowLayout.Flow,
    )

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.buttonRow(spec, sizing) },
        modifier = Modifier.padding(top = 6.dp),
    )
}
