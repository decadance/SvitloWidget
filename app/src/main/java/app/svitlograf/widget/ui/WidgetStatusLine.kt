package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.WidgetHeaderState

/**
 * The header's status, and next to it the actual state from the address's SvitloBot channel
 * (the error colour when it disagrees with the schedule).
 */
@Composable
fun WidgetStatusLine(state: WidgetHeaderState) {
    val colors = LocalWidgetColors.current

    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            state.status,
            style = TextStyle(
                color = colors.onSurface.provider,
                fontSize = state.statusSizeSp.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )

        state.fact?.let { fact ->
            Text(
                fact.text,
                style = TextStyle(
                    color = colors.fact(fact.mismatch).provider,
                    fontSize = 13.sp,
                ),
                maxLines = 1,
                modifier = GlanceModifier
                    .defaultWeight()
                    .padding(start = 6.dp),
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLinePlainLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetStatusLine(WidgetStateFakes.headerPowerOn(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLinePlainDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetStatusLine(WidgetStateFakes.headerPowerOn(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLineActualLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetStatusLine(WidgetStateFakes.headerActual(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLineActualDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetStatusLine(WidgetStateFakes.headerActual(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLineMismatchLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetStatusLine(WidgetStateFakes.headerActualMismatch(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetStatusLineMismatchDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetStatusLine(WidgetStateFakes.headerActualMismatch(LocalContext.current))
}
