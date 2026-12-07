package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.svitlograf.ui.island.NativeIsland
import app.svitlograf.ui.island.SegmentedPickerSpec

@Composable
actual fun ConnectedToggleRow(
    labels: List<String>,
    selected: Int,
    modifier: Modifier,
    onSelect: (index: Int) -> Unit,
) {
    val spec = SegmentedPickerSpec(labels, selectedIndex = selected, onSelect = onSelect)

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.segmentedPicker(spec, sizing) },
        modifier = modifier,
    )
}
