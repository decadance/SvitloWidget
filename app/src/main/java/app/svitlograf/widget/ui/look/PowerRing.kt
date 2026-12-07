package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.Power
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.timeline.TimelineLayers
import app.svitlograf.widget.ui.PowerBadge

/** Today's [ring] with the status badge of [power] in its middle, filling [modifier]. */
@Composable
fun PowerRing(power: Power, ring: TimelineLayers?, modifier: GlanceModifier = GlanceModifier) {
    Box(contentAlignment = Alignment.Center, modifier = modifier) {
        ring?.let { layers ->
            LookMask(layers, ContentScale.Fit, modifier = GlanceModifier.fillMaxSize())
        }

        PowerBadge(power, sizeDp = 50, iconInsetDp = 12)
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 150, heightDp = 150)
@Composable
private fun PowerRingLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.WIDE_DIAL)

    PowerRing(state.power, state.masks?.today, modifier = GlanceModifier.fillMaxSize())
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 150, heightDp = 150)
@Composable
private fun PowerRingDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.WIDE_DIAL)

    PowerRing(state.power, state.masks?.today, modifier = GlanceModifier.fillMaxSize())
}
