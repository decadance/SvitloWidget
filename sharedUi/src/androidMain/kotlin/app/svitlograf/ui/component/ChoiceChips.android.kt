package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.ic_check
import org.jetbrains.compose.resources.painterResource

@Composable
actual fun ChoiceChips(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = modifier,
    ) {
        options.forEach { option ->
            val isSelected = option == selected

            FilterChip(
                selected = isSelected,
                onClick = { onSelect(if (isSelected) null else option) },
                label = { Text(option, textAlign = TextAlign.Center) },
                leadingIcon = if (isSelected) {
                    {
                        Icon(
                            painterResource(Res.drawable.ic_check),
                            null,
                            Modifier.size(FilterChipDefaults.IconSize)
                        )
                    }
                } else null,
                modifier = Modifier.defaultMinSize(minWidth = 56.dp),
            )
        }
    }
}
