package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.section_looks
import app.svitlograf.ui.looksHint
import app.svitlograf.ui.preview.MainScreenFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/** The "Widget look" section: its title and hint above the [WidgetLooksCard] of [widget]. */
@Composable
fun LooksSection(
    widget: WidgetPreviewState,
    sizes: List<WidgetSizeClass>,
    onLook: (WidgetSizeClass, Int) -> Unit,
    onAdd: (WidgetSizeClass) -> Unit,
) {
    Text(
        stringResource(Res.string.section_looks),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 24.dp, bottom = 10.dp),
    )

    Text(
        stringResource(looksHint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 4.dp),
    )

    WidgetLooksCard(widget, sizes, onLook, onAdd)
}

@Preview(name = "Light", heightDp = 900)
@Preview(name = "Dark", heightDp = 900, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LooksSectionDefaultPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            LooksSection(
                widget = MainScreenFakes.liveAndLooks.widget,
                sizes = MainScreenFakes.liveAndLooks.lookSizes,
                onLook = { _, _ -> },
                onAdd = {},
            )
        }
    }
}
