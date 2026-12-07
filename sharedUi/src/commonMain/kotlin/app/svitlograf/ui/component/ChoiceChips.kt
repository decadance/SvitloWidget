package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme

/**
 * Single-choice chips that wrap onto more lines; tapping the [selected] one again clears it (null).
 */
@Composable
expect fun ChoiceChips(
    options: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChoiceChipsSelectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChoiceChips(PreviewFakes.groups, selected = "2.1", onSelect = {})
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ChoiceChipsUnselectedPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ChoiceChips(PreviewFakes.groups, selected = null, onSelect = {})
        }
    }
}
