package app.svitlograf.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.AndroidUiModes.UI_MODE_NIGHT_YES
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.label
import app.svitlograf.ui.preview.WidgetConfigFakes
import app.svitlograf.ui.theme.SvitlografTheme
import org.jetbrains.compose.resources.stringResource

/**
 * A look to pick for a widget: the [preview] drawn at its size, [label] under it, and a primary
 * border while [selected]. The whole card is the button.
 */
@Composable
fun LookOptionCard(
    preview: WidgetPreviewState,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = colors.surfaceContainerHigh,
        border = if (selected) BorderStroke(3.dp, colors.primary) else null,
        modifier = modifier,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(10.dp),
        ) {
            LocalWidgetPreview.current(preview, Modifier)

            Text(
                label,
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurface,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

@Preview(name = "Light")
@Preview(name = "Dark", uiMode = UI_MODE_NIGHT_YES)
@Composable
private fun LookOptionCardSelectionPreview() = SvitlografTheme {
    Surface {
        Column(Modifier.padding(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LookOptionCard(
                    preview = WidgetConfigFakes.smallPreview,
                    label = stringResource(WidgetLook.SHAPE.label),
                    selected = true,
                    onClick = {},
                )

                LookOptionCard(
                    preview = WidgetConfigFakes.smallPreview,
                    label = stringResource(WidgetLook.RING.label),
                    selected = false,
                    onClick = {},
                )
            }
        }
    }
}
