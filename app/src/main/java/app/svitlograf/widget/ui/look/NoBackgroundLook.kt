package app.svitlograf.widget.ui.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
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

/** The 4×1 text on the wallpaper: the status, and the next switch with its countdown. */
@Composable
fun NoBackgroundLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onWallpaper)
    }

    NoBackgroundLookContent(state, countdown)
}

@Composable
private fun NoBackgroundLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Column(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PowerIcon(state.power, BoltStyle.ON_WALLPAPER, sizeDp = 26)

            Text(
                state.texts.status,
                style = TextStyle(
                    color = colors.onWallpaper.provider,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                modifier = GlanceModifier.padding(start = 6.dp),
            )
        }

        Row(GlanceModifier.padding(top = 4.dp)) {
            Text(
                state.texts.label,
                style = TextStyle(color = colors.onWallpaper.provider, fontSize = 15.sp),
                maxLines = 1,
            )

            LookCountdown(
                countdown,
                state.timer,
                idle = null,
                color = colors.onWallpaper,
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 100)
@Composable
private fun NoBackgroundLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.NO_BACKGROUND)

    Box(
        GlanceModifier
            .fillMaxSize()
            .background(WidgetColorsFakes.wallpaper),
    ) {
        NoBackgroundLookContent(
            state,
            countdown = LookStateFakes.timerViews(ctx, state, colors.onWallpaper),
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 100)
@Composable
private fun NoBackgroundLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.NO_BACKGROUND)

    Box(
        GlanceModifier
            .fillMaxSize()
            .background(WidgetColorsFakes.wallpaper),
    ) {
        NoBackgroundLookContent(
            state,
            countdown = LookStateFakes.timerViews(ctx, state, colors.onWallpaper),
        )
    }
}
