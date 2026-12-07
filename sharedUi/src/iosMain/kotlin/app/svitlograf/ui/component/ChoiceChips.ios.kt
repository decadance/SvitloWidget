package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.svitlograf.ui.island.ChoiceChipsSpec
import app.svitlograf.ui.island.NativeIsland

@Composable
actual fun ChoiceChips(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier,
) {
    val spec = ChoiceChipsSpec(options, selected, onSelect)

    NativeIsland(
        spec = spec,
        make = { components, sizing -> components.choiceChips(spec, sizing) },
        modifier = modifier,
    )
}
