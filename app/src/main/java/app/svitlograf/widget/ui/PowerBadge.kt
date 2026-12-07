package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.Power
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.LocalWidgetColors

/**
 * The status badge: the bolt on the state's cookie, [sizeDp] square, the bolt [iconInsetDp] in
 * from each side.
 */
@Composable
fun PowerBadge(
    power: Power,
    sizeDp: Int,
    iconInsetDp: Int,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(sizeDp.dp)
            .background(
                ImageProvider(colors.badgeShape(power)),
                colorFilter = colors.badgeContainer(power).drawableTint,
            ),
    ) {
        PowerIcon(power, BoltStyle.ON_CONTAINER, sizeDp = sizeDp - 2 * iconInsetDp)
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun PowerBadgeOnLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    PowerBadge(Power.ON, sizeDp = 46, iconInsetDp = 11)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun PowerBadgeOnDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    PowerBadge(Power.ON, sizeDp = 46, iconInsetDp = 11)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun PowerBadgeOffLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    PowerBadge(Power.OFF, sizeDp = 46, iconInsetDp = 11)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 80)
@Composable
private fun PowerBadgeOffDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    PowerBadge(Power.OFF, sizeDp = 46, iconInsetDp = 11)
}
