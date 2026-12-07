package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.timeline.TimelineLayers

/** A day's horizontal [bar], as wide as its container and [heightDp] high; null draws nothing. */
@Composable
fun LookBar(bar: TimelineLayers?, heightDp: Int) {
    bar?.let { layers ->
        LookMask(
            layers,
            ContentScale.FillBounds,
            modifier = GlanceModifier
                .fillMaxWidth()
                .height(heightDp.dp),
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun LookBarLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.COUNTDOWN)

    LookBar(state.masks?.today, heightDp = 16)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun LookBarDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.COUNTDOWN)

    LookBar(state.masks?.today, heightDp = 16)
}
