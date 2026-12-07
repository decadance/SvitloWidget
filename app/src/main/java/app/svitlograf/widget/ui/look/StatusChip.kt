package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Row
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.model.Power
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.ui.PowerIcon

/** The [status] with the bolt, in a pill of [power]'s container colour. */
@Composable
fun StatusChip(power: Power, status: String) {
    val colors = LocalWidgetColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .height(32.dp)
            .background(
                ImageProvider(colors.pillShape(power)),
                colorFilter = colors.badgeContainer(power).drawableTint,
            )
            .padding(start = 8.dp, end = 12.dp),
    ) {
        PowerIcon(power, BoltStyle.ON_CONTAINER, sizeDp = 18)

        Text(
            status,
            style = TextStyle(
                color = colors.badgeContent(power).provider,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            modifier = GlanceModifier.padding(start = 6.dp),
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 180)
@Composable
private fun StatusChipLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.TWO_DAYS)

    StatusChip(state.power, state.texts.status)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 180)
@Composable
private fun StatusChipDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.TWO_DAYS)

    StatusChip(state.power, state.texts.status)
}
