package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.Region
import app.svitlograf.sharedui.resources.region
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * A dropdown of [regions] sorted by their localized name, showing [selected].
 * Without data ([hasData] false) it shows "no data yet" and stays closed.
 */
@Composable
expect fun RegionField(
    regions: List<Region>,
    selected: Region?,
    hasData: Boolean,
    onSelect: (regionId: String) -> Unit,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun RegionFieldSelectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            RegionField(PreviewFakes.regions, PreviewFakes.region, hasData = true) {}
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun RegionFieldNoDataPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            RegionField(emptyList(), selected = null, hasData = false) {}
        }
    }
}
