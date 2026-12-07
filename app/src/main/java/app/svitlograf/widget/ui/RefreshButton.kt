package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.background
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.R
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.LocalWidgetColors

/**
 * The refresh button, [sizeDp] square with its icon [iconInsetDp] in from each side; a tap runs
 * [onRefresh], and without it the button ignores taps.
 */
@Composable
fun RefreshButton(
    description: String,
    sizeDp: Int,
    iconInsetDp: Int,
    onRefresh: Action?,
) {
    val colors = LocalWidgetColors.current
    val buttonModifier = GlanceModifier
        .size(sizeDp.dp)
        .background(
            ImageProvider(R.drawable.shape_refresh),
            colorFilter = colors.pill.drawableTint,
        )
        .padding(iconInsetDp.dp)

    Image(
        ImageProvider(R.drawable.ic_refresh),
        contentDescription = description,
        colorFilter = ColorFilter.tint(colors.onPill.provider),
        modifier = onRefresh?.let { buttonModifier.clickable(it) } ?: buttonModifier,
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun RefreshButtonLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    RefreshButton("Refresh", sizeDp = 48, iconInsetDp = 12, onRefresh = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun RefreshButtonDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    RefreshButton("Refresh", sizeDp = 48, iconInsetDp = 12, onRefresh = null)
}
