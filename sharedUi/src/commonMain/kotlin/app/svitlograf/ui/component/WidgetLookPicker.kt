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
import app.svitlograf.sharedui.resources.widget_style_hint
import app.svitlograf.sharedui.resources.widget_style_title
import app.svitlograf.ui.preview.WidgetConfigFakes
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.ui.widgetconfig.WidgetLookRowState
import org.jetbrains.compose.resources.stringResource

/**
 * The widget's look picker: a title and hint above a [WidgetLookRow] per size in [rows], all drawn
 * on [preview]. [onPick] gets the size and the look index, or null for the app's look.
 */
@Composable
fun WidgetLookPicker(
    preview: WidgetPreviewState,
    rows: List<WidgetLookRowState>,
    onPick: (WidgetSizeClass, Int?) -> Unit,
) {
    Text(
        stringResource(Res.string.widget_style_title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, top = 24.dp, bottom = 10.dp),
    )

    Text(
        stringResource(Res.string.widget_style_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )

    rows.forEach { row ->
        WidgetLookRow(row, preview) { index -> onPick(row.size, index) }
    }
}

@Preview(name = "Light", heightDp = 1400)
@Preview(name = "Dark", heightDp = 1400, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLookPickerAllSizesPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLookPicker(
                preview = WidgetConfigFakes.preview,
                rows = WidgetConfigFakes.rows,
                onPick = { _, _ -> },
            )
        }
    }
}
