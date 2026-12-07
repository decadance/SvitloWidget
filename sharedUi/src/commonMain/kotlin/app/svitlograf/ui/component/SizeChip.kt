package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.pickerLabel
import app.svitlograf.ui.theme.SvitlografTheme

/** A chip that picks [size] to show its looks, with the size's footprint as its icon. */
@Composable
fun SizeChip(
    size: WidgetSizeClass,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(size.pickerLabel()) },
        leadingIcon = { SizeFootprint(size) },
        modifier = modifier,
    )
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun SizeChipSelectionPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SizeChip(WidgetSizeClass.S11, selected = false, onClick = {})

                SizeChip(WidgetSizeClass.S22, selected = true, onClick = {})

                SizeChip(WidgetSizeClass.S43, selected = false, onClick = {})
            }
        }
    }
}
