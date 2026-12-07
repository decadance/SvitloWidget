package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.timeline.TimelineLayers

/** A day's [bar] under its [label], the label [labelTopPaddingDp] below whatever is above. */
@Composable
fun DayBar(label: String, bar: TimelineLayers?, labelTopPaddingDp: Int) {
    val colors = LocalWidgetColors.current

    Text(
        label,
        style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 12.sp),
        maxLines = 1,
        modifier = GlanceModifier.padding(top = labelTopPaddingDp.dp),
    )

    Spacer(GlanceModifier.height(4.dp))

    LookBar(bar, heightDp = 20)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun DayBarLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.TWO_DAYS)

    Column { DayBar(state.texts.today, state.masks?.today, labelTopPaddingDp = 0) }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210)
@Composable
private fun DayBarDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.TWO_DAYS)

    Column { DayBar(state.texts.tomorrow, state.masks?.tomorrow, labelTopPaddingDp = 0) }
}
