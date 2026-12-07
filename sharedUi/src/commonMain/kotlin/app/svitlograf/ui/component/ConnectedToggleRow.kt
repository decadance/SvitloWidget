package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.PreviewFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * A single-choice row of connected toggle buttons of equal width; [selected] is an index into
 * [labels].
 */
@Composable
expect fun ConnectedToggleRow(
    labels: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (index: Int) -> Unit,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun ConnectedToggleRowLanguagesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            ConnectedToggleRow(
                PreviewFakes.languages.map { stringResource(it.label) },
                selected = 0
            ) {}
        }
    }
}
