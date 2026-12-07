package app.svitlograf.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.description
import app.svitlograf.ui.label
import app.svitlograf.ui.pickerLabel
import app.svitlograf.ui.preview.MainScreenFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

private val STAGE_HEIGHT = 250.dp

/** The preview is scaled up to fill the stage, but not beyond this. */
private const val MAX_SCALE = 2.2f

/**
 * One page of the looks card: [widget] at [size] on a stage, the looks to pick from, a line about
 * the chosen one and a button that adds it to the home screen.
 */
@Composable
fun WidgetLookPage(
    size: WidgetSizeClass,
    widget: WidgetPreviewState,
    onLook: (WidgetSizeClass, Int) -> Unit,
    onAdd: (WidgetSizeClass) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val sized = remember(widget, size) { widget.sized(size) }

    Column(modifier.padding(horizontal = 16.dp)) {
        BoxWithConstraints(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .fillMaxWidth()
                .height(STAGE_HEIGHT)
                .background(
                    color = colors.surfaceContainerHighest,
                    shape = RoundedCornerShape(24.dp),
                ),
        ) {
            val scale = minOf(
                (maxWidth - 40.dp) / size.previewWidthDp.dp,
                (STAGE_HEIGHT - 36.dp) / size.previewHeightDp.dp,
                MAX_SCALE,
            )

            LocalWidgetPreview.current(
                sized,
                Modifier.graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                },
            )
        }

        Text(
            size.pickerLabel(),
            style = MaterialTheme.typography.titleMedium,
            color = colors.onSurface,
            modifier = Modifier.padding(start = 4.dp, top = 14.dp),
        )

        ConnectedToggleRow(
            labels = size.looks.map { look -> stringResource(look.label) },
            selected = widget.looks.index(size),
            modifier = Modifier.padding(top = 8.dp),
        ) { index -> onLook(size, index) }

        Text(
            stringResource(widget.looks.look(size).description),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant,
            minLines = 2,
            modifier = Modifier.padding(start = 4.dp, top = 10.dp, end = 4.dp),
        )

        AddToHomeButton(
            size = size,
            onClick = { onAdd(size) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp),
        )
    }
}

@Preview(name = "Light", heightDp = 700)
@Preview(name = "Dark", heightDp = 700, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLookPageWideDialPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLookPage(
                size = WidgetSizeClass.S42,
                widget = MainScreenFakes.liveAndLooks.widget,
                onLook = { _, _ -> },
                onAdd = {},
            )
        }
    }
}

@Preview(name = "Light", heightDp = 700)
@Preview(name = "Dark", heightDp = 700, uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun WidgetLookPageSmallSizePreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            WidgetLookPage(
                size = WidgetSizeClass.S11,
                widget = MainScreenFakes.liveAndLooks.widget,
                onLook = { _, _ -> },
                onAdd = {},
            )
        }
    }
}
