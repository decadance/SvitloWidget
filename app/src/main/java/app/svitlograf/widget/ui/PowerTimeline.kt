package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxWidth
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.timeline.TimelineLayers

/** The day timeline: its alpha masks stacked bottom to top, each tinted with its colour role. */
@Composable
fun PowerTimeline(layers: TimelineLayers, modifier: GlanceModifier = GlanceModifier) {
    val colors = LocalWidgetColors.current
    val tintedLayers = listOf(
        layers.track to colors.track,
        layers.on to colors.powerOn,
        layers.off to colors.powerOff,
        layers.text to colors.onSurfaceVariant,
        layers.marker to colors.onSurface,
    )

    Box(modifier.fillMaxWidth()) {
        for ((bitmap, color) in tintedLayers) {
            if (bitmap != null) {
                Image(
                    ImageProvider(bitmap),
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    colorFilter = ColorFilter.tint(color.provider),
                    modifier = GlanceModifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun PowerTimelineTwoDaysLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    PowerTimeline(WidgetStateFakes.timeline(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun PowerTimelineTwoDaysDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    PowerTimeline(WidgetStateFakes.timeline(LocalContext.current))
}
