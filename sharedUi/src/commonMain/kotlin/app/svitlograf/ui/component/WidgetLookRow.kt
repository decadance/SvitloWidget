package app.svitlograf.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.sharedui.resources.Res
import app.svitlograf.sharedui.resources.widget_style_app
import app.svitlograf.sharedui.resources.widget_style_now
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.WidgetConfigFakes
import app.svitlograf.ui.theme.SvitlografTheme
import app.svitlograf.ui.widgetconfig.WidgetLookRowState
import org.jetbrains.compose.resources.stringResource

/**
 * The looks a widget can have at one size, to pick from: first "same as in the app", then each
 * look, all drawn on [preview]. [onPick] gets the look index, or null for the app's look.
 */
@Composable
fun WidgetLookRow(
    row: WidgetLookRowState,
    preview: WidgetPreviewState,
    onPick: (index: Int?) -> Unit,
) {
    val size = row.size
    val title = if (row.current) {
        stringResource(Res.string.widget_style_now, size.label)
    } else {
        size.label
    }

    Text(
        title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp),
    )

    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            LookOptionCard(
                preview = remember(preview, size) { preview.sized(size) },
                label = stringResource(
                    Res.string.widget_style_app,
                    stringResource(row.appLook.label),
                ),
                selected = row.picked == null,
                onClick = { onPick(null) },
            )
        }

        itemsIndexed(size.looks) { index, look ->
            LookOptionCard(
                preview = remember(preview, size, index) {
                    preview.sized(size, preview.looks.with(size, index))
                },
                label = stringResource(look.label),
                selected = row.picked == index,
                onClick = { onPick(index) },
            )
        }
    }
}

@Preview(name = "Light", heightDp = 400)
@Preview(name = "Dark", heightDp = 400, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLookRowCurrentSizePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLookRow(
                row = WidgetConfigFakes.currentRow,
                preview = WidgetConfigFakes.preview,
                onPick = {},
            )
        }
    }
}

@Preview(name = "Light", heightDp = 500)
@Preview(name = "Dark", heightDp = 500, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLookRowAppLookPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLookRow(
                row = WidgetConfigFakes.appLookRow,
                preview = WidgetConfigFakes.preview,
                onPick = {},
            )
        }
    }
}
