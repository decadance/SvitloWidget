package app.svitlograf.ui.component

import androidx.compose.runtime.Composable
import app.svitlograf.model.Place
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.add_place
import app.svitlograf.ui.island.NativeIsland
import app.svitlograf.ui.island.PlaceSelectorSpec
import app.svitlograf.ui.label
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun PlaceChips(
    places: List<Place>,
    selectedId: Int,
    canAdd: Boolean,
    onSelect: (placeId: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val addLabel = stringResource(Res.string.add_place)
    val spec = PlaceSelectorSpec(
        labels = places.map { place -> place.label() },
        ids = places.map { place -> place.id },
        selectedId = selectedId,
        addLabel = addLabel.takeIf { canAdd },
        onSelect = onSelect,
        onAdd = onAdd,
    )

    NativeIsland(spec, make = { components, sizing -> components.placeSelector(spec, sizing) })
}
