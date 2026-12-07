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
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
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

/** The 4×2 dial: today as a ring with the badge in it, beside the status and countdown. */
@Composable
fun WideDialLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurface)
    }

    WideDialLookContent(state, countdown)
}

@Composable
private fun WideDialLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(12.dp),
    ) {
        // The ring has a width of its own: its square mask is scaled to fit it.
        PowerRing(
            state.power,
            state.masks?.today,
            modifier = GlanceModifier
                .width(120.dp)
                .fillMaxHeight(),
        )

        Column(
            GlanceModifier
                .defaultWeight()
                .padding(start = 14.dp),
        ) {
            Text(
                state.texts.status,
                style = TextStyle(
                    color = colors.onSurface.provider,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )

            Text(
                state.texts.label,
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.padding(top = 4.dp),
            )

            LookCountdown(
                countdown,
                state.timer,
                idle = state.texts.time,
                color = colors.onSurface,
                modifier = GlanceModifier.padding(top = 2.dp),
            )

            state.texts.intervals?.let { intervals ->
                Text(
                    intervals,
                    style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 12.sp),
                    maxLines = 2,
                    modifier = GlanceModifier.padding(top = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 210)
@Composable
private fun WideDialLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.WIDE_DIAL)

    WideDialLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 210)
@Composable
private fun WideDialLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.WIDE_DIAL)

    WideDialLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}
