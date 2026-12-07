package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.PowerIcon
import app.svitlograf.widget.ui.WidgetTheme

/** The 1×1 time: the next switch's time, big, on a tile in the state's colours. */
@Composable
fun TimeLook(state: LookState) {
    val colors = LocalWidgetColors.current
    val textColor = colors.badgeContent(state.power).provider

    Column(
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(colors.tileShape(state.power)),
                colorFilter = colors.badgeContainer(state.power).drawableTint,
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        PowerIcon(state.power, BoltStyle.ON_CONTAINER, sizeDp = 22)

        Text(
            state.texts.untilWord,
            style = TextStyle(
                color = textColor,
                fontSize = state.texts.untilWordSp.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )

        Text(
            state.texts.time,
            style = TextStyle(
                color = textColor,
                fontSize = state.texts.timeSp.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            ),
            maxLines = 1,
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(top = 2.dp),
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 100)
@Composable
private fun TimeLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val state = LookStateFakes.powerOn(LocalContext.current, WidgetLook.TIME)

    TimeLook(state)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 100)
@Composable
private fun TimeLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val state = LookStateFakes.powerOff(LocalContext.current, WidgetLook.TIME)

    TimeLook(state)
}
