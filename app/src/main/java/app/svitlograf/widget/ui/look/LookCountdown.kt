package app.svitlograf.widget.ui.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.Box
import androidx.glance.layout.wrapContentSize
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.widget.TimerStyle
import app.svitlograf.widget.WidgetColor
import app.svitlograf.widget.look.LookTimer

/**
 * A look's countdown: the [timer]'s chronometer [countdown] (null when there is nothing to count
 * down to), or [idle] in the timer's size and weight in its place; a null [idle] shows nothing.
 */
@Composable
fun LookCountdown(
    countdown: RemoteViews?,
    timer: LookTimer,
    idle: String?,
    color: WidgetColor,
    modifier: GlanceModifier = GlanceModifier,
) {
    if (countdown != null) {
        Box(modifier) {
            // Glance fills the container with an AndroidRemoteViews on Android 12+ unless told so.
            AndroidRemoteViews(countdown, GlanceModifier.wrapContentSize())
        }
    } else if (idle != null) {
        Text(
            idle,
            style = TextStyle(
                color = color.provider,
                fontSize = timer.textSizeSp.sp,
                fontWeight = if (timer.style == TimerStyle.REGULAR) {
                    FontWeight.Normal
                } else {
                    FontWeight.Medium
                },
            ),
            maxLines = 1,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 140)
@Composable
private fun LookCountdownRunningLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.COUNTDOWN)

    LookCountdown(
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
        timer = state.timer,
        idle = state.texts.time,
        color = colors.onSurface,
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 140)
@Composable
private fun LookCountdownIdleDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.notSet(LocalContext.current, WidgetLook.COUNTDOWN)

    LookCountdown(
        countdown = null,
        timer = state.timer,
        idle = state.texts.time,
        color = colors.onSurface,
    )
}
