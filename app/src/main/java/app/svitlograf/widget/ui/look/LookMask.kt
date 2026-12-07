package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.timeline.TimelineLayers

/**
 * A look's bar or ring: its alpha masks stacked bottom to top, each tinted with its colour role,
 * stretched over [modifier]'s size by [contentScale] ([ContentScale.FillBounds] for bars,
 * [ContentScale.Fit] for the square rings).
 */
@Composable
fun LookMask(
    layers: TimelineLayers,
    contentScale: ContentScale,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current
    val tintedLayers = listOf(
        layers.track to colors.track,
        layers.on to colors.powerOn,
        layers.off to colors.powerOff,
        layers.text to colors.onSurfaceVariant,
        layers.marker to colors.onSurface,
    )

    Box(modifier) {
        for ((bitmap, color) in tintedLayers) {
            if (bitmap != null) {
                Image(
                    ImageProvider(bitmap),
                    contentDescription = null,
                    contentScale = contentScale,
                    colorFilter = ColorFilter.tint(color.provider),
                    modifier = GlanceModifier.fillMaxSize(),
                )
            }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun LookMaskBarLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.COUNTDOWN)

    LookMask(
        requireNotNull(state.masks?.today),
        ContentScale.FillBounds,
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(16.dp),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun LookMaskBarDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.COUNTDOWN)

    LookMask(
        requireNotNull(state.masks?.today),
        ContentScale.FillBounds,
        modifier = GlanceModifier
            .fillMaxWidth()
            .height(16.dp),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 140, heightDp = 140)
@Composable
private fun LookMaskRingLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.DIAL)

    LookMask(
        requireNotNull(state.masks?.today),
        ContentScale.Fit,
        modifier = GlanceModifier.size(108.dp),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 140, heightDp = 140)
@Composable
private fun LookMaskRingDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.DIAL)

    LookMask(
        requireNotNull(state.masks?.today),
        ContentScale.Fit,
        modifier = GlanceModifier.size(108.dp),
    )
}
