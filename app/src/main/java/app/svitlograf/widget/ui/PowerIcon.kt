package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.R
import app.svitlograf.model.Power
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.LocalWidgetColors

/** The bolt, crossed out while the power is off, [sizeDp] square and tinted for [style]. */
@Composable
fun PowerIcon(
    power: Power,
    style: BoltStyle,
    sizeDp: Int,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    Image(
        ImageProvider(if (power == Power.OFF) R.drawable.ic_bolt_off else R.drawable.ic_bolt),
        contentDescription = null,
        colorFilter = ColorFilter.tint(colors.bolt(power, style).provider),
        modifier = modifier.size(sizeDp.dp),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 56)
@Composable
private fun PowerIconOnLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    PowerIcon(Power.ON, BoltStyle.ACCENT, sizeDp = 24)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 56)
@Composable
private fun PowerIconOffDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    PowerIcon(Power.OFF, BoltStyle.ACCENT, sizeDp = 24)
}
