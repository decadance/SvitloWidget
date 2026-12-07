package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.WidgetHeaderState

/** The status badge, status and subtitle, and the refresh button that runs [onRefresh]. */
@Composable
fun WidgetHeader(
    state: WidgetHeaderState,
    onRefresh: Action?,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth(),
    ) {
        state.badge?.let { badge ->
            PowerBadge(badge.power, sizeDp = 46, iconInsetDp = 11)
        }

        // Keeps the status's start inset when there's no badge.
        Column(
            GlanceModifier
                .defaultWeight()
                .padding(start = 12.dp),
        ) {
            WidgetStatusLine(state)

            Text(
                state.subtitle,
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                maxLines = 1,
            )
        }

        state.refreshDescription?.let { description ->
            Spacer(GlanceModifier.width(8.dp))

            RefreshButton(description, sizeDp = 48, iconInsetDp = 12, onRefresh)
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderPowerOnLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerPowerOn(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderPowerOnDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerPowerOn(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderPowerOffLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerPowerOff(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderPowerOffDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerPowerOff(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderNotSetLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerNotSet(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderNotSetDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerNotSet(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerActual(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerActual(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualMismatchLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerActualMismatch(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualMismatchDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerActualMismatch(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualUnknownLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.headerActualUnknown(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun WidgetHeaderActualUnknownDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.headerActualUnknown(LocalContext.current), onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MINI_WIDTH_DP)
@Composable
private fun WidgetHeaderMiniLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    WidgetHeader(WidgetStateFakes.mini(LocalContext.current).header, onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MINI_WIDTH_DP)
@Composable
private fun WidgetHeaderMiniDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    WidgetHeader(WidgetStateFakes.mini(LocalContext.current).header, onRefresh = null)
}
