package app.svitlograf.widget.ui.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.PowerIcon
import app.svitlograf.widget.ui.WidgetTheme

/** The 2×1 pill: the state's container with a dot, the next switch and its countdown. */
@Composable
fun PillLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.badgeContent(state.power))
    }

    PillLookContent(state, countdown)
}

@Composable
private fun PillLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current
    val textColor = colors.badgeContent(state.power)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(colors.pillShape(state.power)),
                colorFilter = colors.badgeContainer(state.power).drawableTint,
            )
            .padding(start = 10.dp, end = 14.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = GlanceModifier
                .size(44.dp)
                .background(
                    ImageProvider(colors.dotShape(state.power)),
                    colorFilter = colors.dotColor(state.power).drawableTint,
                ),
        ) {
            PowerIcon(state.power, BoltStyle.INVERSE, sizeDp = 22)
        }

        Column(
            GlanceModifier
                .defaultWeight()
                .padding(start = 8.dp),
        ) {
            Text(
                state.texts.until,
                style = TextStyle(
                    color = textColor.provider,
                    fontSize = state.texts.untilSp.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )

            LookCountdown(
                countdown,
                state.timer,
                idle = null,
                color = textColor,
                modifier = GlanceModifier.padding(top = 2.dp),
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun PillLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.PILL)

    PillLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.badgeContent(state.power)),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun PillLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.PILL)

    PillLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.badgeContent(state.power)),
    )
}
