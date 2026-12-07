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
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.R
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.WidgetTheme

/** The 2×2 two days: a status chip over today's and tomorrow's bars and the countdown. */
@Composable
fun TwoDaysLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurface)
    }

    TwoDaysLookContent(state, countdown)
}

@Composable
private fun TwoDaysLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Column(
        GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(14.dp),
    ) {
        StatusChip(state.power, state.texts.status)

        DayBar(state.texts.today, state.masks?.today, labelTopPaddingDp = 10)

        DayBar(state.texts.tomorrow, state.masks?.tomorrow, labelTopPaddingDp = 6)

        Spacer(GlanceModifier.defaultWeight())

        Row {
            Text(
                state.texts.until,
                style = TextStyle(color = colors.onSurface.provider, fontSize = 13.sp),
                maxLines = 1,
            )

            LookCountdown(
                countdown,
                state.timer,
                idle = null,
                color = colors.onSurface,
                modifier = GlanceModifier.padding(start = 4.dp),
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 210)
@Composable
private fun TwoDaysLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.TWO_DAYS)

    TwoDaysLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 210)
@Composable
private fun TwoDaysLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.TWO_DAYS)

    TwoDaysLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}
