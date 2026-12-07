package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.theme.SvitlografTheme

/** One chip per size, the [selected] one checked; picking a chip reports its index. */
@Composable
expect fun SizeChipRow(
    sizes: List<WidgetSizeClass>,
    selected: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SizeChipRowSelectionPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            SizeChipRow(WidgetSizeClass.entries, selected = 3, onSelect = {})
        }
    }
}
