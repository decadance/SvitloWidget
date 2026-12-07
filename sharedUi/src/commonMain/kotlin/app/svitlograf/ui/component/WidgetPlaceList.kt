package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.preview.WidgetConfigFakes
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.ui.theme.segShape
import app.svitlograf.ui.widgetconfig.WidgetConfigItem

/** The addresses a widget can show as one segmented list, [selectedId] checked. */
@Composable
fun WidgetPlaceList(
    items: List<WidgetConfigItem>,
    selectedId: Int?,
    onSelect: (placeId: Int) -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(top = 20.dp),
    ) {
        items.forEachIndexed { index, item ->
            WidgetPlaceCard(
                item.place,
                item.region,
                item.power,
                selected = item.place.id == selectedId,
                shape = segShape(index, items.size),
                onClick = { onSelect(item.place.id) },
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetPlaceListThreePlacesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetPlaceList(
                items = WidgetConfigFakes.bound.items,
                selectedId = WidgetConfigFakes.bound.current,
                onSelect = {},
            )
        }
    }
}
