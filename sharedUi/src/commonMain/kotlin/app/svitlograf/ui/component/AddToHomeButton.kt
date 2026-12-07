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

/**
 * The full-width "Add to home screen" button of a look page for [size]; on iOS the Lock Screen
 * sizes say so.
 */
@Composable
expect fun AddToHomeButton(
    size: WidgetSizeClass,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
)

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun AddToHomeButtonDefaultPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            AddToHomeButton(size = WidgetSizeClass.S22, onClick = {})
        }
    }
}
