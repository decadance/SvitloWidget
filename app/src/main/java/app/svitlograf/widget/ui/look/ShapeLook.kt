package app.svitlograf.widget.ui.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.PowerIcon
import app.svitlograf.widget.ui.WidgetTheme

/** The 1×1 tile: the status cookie with the bolt and the countdown on it. */
@Composable
fun ShapeLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.badgeContent(state.power))
    }

    ShapeLookContent(state, countdown)
}

@Composable
private fun ShapeLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Box(
        contentAlignment = Alignment.Center,
        modifier = GlanceModifier.fillMaxSize(),
    ) {
        Image(
            ImageProvider(colors.badgeShape(state.power)),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            colorFilter = colors.badgeContainer(state.power).drawableTint,
            modifier = GlanceModifier.fillMaxSize(),
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = GlanceModifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
        ) {
            PowerIcon(state.power, BoltStyle.ON_CONTAINER, sizeDp = 24)

            LookCountdown(
                countdown,
                state.timer,
                idle = state.texts.time,
                color = colors.badgeContent(state.power),
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 100)
@Composable
private fun ShapeLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.SHAPE)

    ShapeLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.badgeContent(state.power)),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 100)
@Composable
private fun ShapeLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.SHAPE)

    ShapeLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.badgeContent(state.power)),
    )
}
