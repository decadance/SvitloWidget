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
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.svitlograf.R
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.WidgetTheme

/** The 2×1 countdown over today's bar, with the next switch beside it. */
@Composable
fun CountdownBarLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurface)
    }

    CountdownBarLookContent(state, countdown)
}

@Composable
private fun CountdownBarLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Column(
        GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .fillMaxWidth()
                .defaultWeight(),
        ) {
            LookCountdown(
                countdown,
                state.timer,
                idle = state.texts.time,
                color = colors.onSurface,
                modifier = GlanceModifier.defaultWeight(),
            )

            Text(
                state.texts.twoLine,
                style = TextStyle(
                    color = colors.onSurfaceVariant.provider,
                    fontSize = 12.sp,
                    textAlign = TextAlign.End,
                ),
                maxLines = 2,
            )
        }

        LookBar(state.masks?.today, heightDp = 14)
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun CountdownBarLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.COUNTDOWN_BAR)

    CountdownBarLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun CountdownBarLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.COUNTDOWN_BAR)

    CountdownBarLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
    )
}
