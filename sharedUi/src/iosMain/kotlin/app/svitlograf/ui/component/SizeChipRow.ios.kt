package app.svitlograf.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.pickerLabel

@Composable
actual fun SizeChipRow(
    sizes: List<WidgetSizeClass>,
    selected: Int,
    onSelect: (index: Int) -> Unit,
    modifier: Modifier,
) {
    val labels = sizes.map { size -> size.pickerLabel() }

    // Tapping the checked chip again reports null: the size stays.
    ChoiceChips(
        options = labels,
        selected = labels.getOrNull(selected),
        onSelect = { label -> label?.let { onSelect(labels.indexOf(it)) } },
        modifier = modifier.padding(horizontal = 16.dp),
    )
}
