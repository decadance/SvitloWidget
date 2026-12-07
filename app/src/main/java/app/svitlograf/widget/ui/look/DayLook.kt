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
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.R
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.BoltStyle
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.PowerIcon
import app.svitlograf.widget.ui.WidgetTheme

/** The 1×2 day: today as a vertical bar, with the bolt, countdown and next switch. */
@Composable
fun DayLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurface)
    }

    DayLookContent(state, countdown)
}

@Composable
private fun DayLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Row(
        GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(start = 8.dp, end = 4.dp, top = 14.dp, bottom = 14.dp),
    ) {
        state.masks?.today?.let { bar ->
            LookMask(
                bar,
                ContentScale.FillBounds,
                modifier = GlanceModifier
                    .width(12.dp)
                    .fillMaxHeight(),
            )
        }

        Column(
            GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .padding(start = 3.dp),
        ) {
            Text(
                "00",
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 11.sp),
                maxLines = 1,
            )

            Spacer(GlanceModifier.defaultWeight())

            PowerIcon(state.power, BoltStyle.ACCENT, sizeDp = 20)

            LookCountdown(
                countdown,
                state.timer,
                idle = state.texts.time,
                color = colors.onSurface,
                modifier = GlanceModifier.padding(top = 2.dp),
            )

            Text(
                state.texts.until,
                style = TextStyle(
                    color = colors.onSurfaceVariant.provider,
                    fontSize = state.texts.untilSp.sp,
                ),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 2.dp),
            )

            Spacer(GlanceModifier.defaultWeight())

            Text(
                "24",
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 11.sp),
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 210)
@Composable
private fun DayLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.DAY)

    DayLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 100, heightDp = 210)
@Composable
private fun DayLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.DAY)

    DayLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}
