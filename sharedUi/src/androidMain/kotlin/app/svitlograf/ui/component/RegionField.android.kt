package app.svitlograf.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.unit.dp
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Region
import app.svitlograf.model.sortedByName
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.no_data_yet
import app.svitlograf.sharedui.resources.region
import org.jetbrains.compose.resources.stringResource

@Composable
actual fun RegionField(
    regions: List<Region>,
    selected: Region?,
    hasData: Boolean,
    onSelect: (regionId: String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val language = AppLanguage.ofTexts(LocalLocale.current.language).tag
    val sortedRegions = remember(regions, language) { regions.sortedByName(language) }

    ExposedDropdownMenuBox(expanded, onExpandedChange = { if (hasData) expanded = it }) {
        OutlinedTextField(
            value = if (!hasData) {
                stringResource(Res.string.no_data_yet)
            } else {
                selected?.name(language).orEmpty()
            },
            onValueChange = {},
            readOnly = true,
            enabled = hasData,
            label = { Text(stringResource(Res.string.region)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                .fillMaxWidth(),
        )

        ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            sortedRegions.forEach { region ->
                DropdownMenuItem(
                    text = { Text(region.name(language)) },
                    onClick = {
                        onSelect(region.id)
                        expanded = false
                    },
                )
            }
        }
    }
}
