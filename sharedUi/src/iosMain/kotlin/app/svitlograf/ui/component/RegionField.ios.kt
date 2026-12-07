package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import app.svitlograf.model.Region
import app.svitlograf.model.sortedByName
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.no_data_yet
import app.svitlograf.sharedui.resources.region
import app.svitlograf.ui.island.MenuPickerSpec
import app.svitlograf.ui.island.NativeIsland
import app.svitlograf.ui.textLanguage
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun RegionField(
    regions: List<Region>,
    selected: Region?,
    hasData: Boolean,
    onSelect: (regionId: String) -> Unit,
) {
    val language = textLanguage().tag
    val sortedRegions = remember(regions, language) { regions.sortedByName(language) }
    val noDataText = stringResource(Res.string.no_data_yet)
    val spec = MenuPickerSpec(
        label = stringResource(Res.string.region),
        valueText = if (hasData) selected?.name(language).orEmpty() else noDataText,
        options = sortedRegions.map { region -> region.name(language) },
        selectedIndex = sortedRegions.indexOfFirst { region -> region.id == selected?.id },
        enabled = hasData,
        onSelect = { index -> onSelect(sortedRegions[index].id) },
    )

    NativeIsland(spec, make = { components, sizing -> components.menuPicker(spec, sizing) })
}
