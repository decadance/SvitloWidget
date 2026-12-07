package app.svitlograf.widget.ui

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.padding
import androidx.glance.layout.wrapContentSize
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.R
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.CountdownState
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors

/** The pill under the header: the next switch and a live countdown to it, or the idle text. */
@Composable
fun CountdownPill(state: CountdownState, modifier: GlanceModifier = GlanceModifier) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.endElapsed, state.textSizeSp, state.style, colors.onPill)
    }

    CountdownPillContent(state, countdown, modifier)
}

/** [countdown] is the [state]'s chronometer; null shows the label alone. */
@Composable
private fun CountdownPillContent(
    state: CountdownState,
    countdown: RemoteViews?,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    // Glance folds every padding inside the background, so the caller's spacing goes on a box
    // around the pill rather than on the pill itself.
    Box(modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .background(
                    ImageProvider(R.drawable.shape_pill),
                    colorFilter = colors.pill.drawableTint,
                )
                .padding(horizontal = 14.dp, vertical = 7.dp),
        ) {
            // The label ends with its own separator ("… · in "): the countdown follows directly.
            Text(
                state.label,
                style = TextStyle(
                    color = colors.onPill.provider,
                    fontSize = state.textSizeSp.sp,
                ),
                maxLines = 1,
            )

            if (countdown != null) {
                AndroidRemoteViews(countdown, GlanceModifier.wrapContentSize())
            }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillCountdownLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdown(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.light),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillCountdownDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdown(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.dark),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillIdleLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdownIdle(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.light),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillIdleDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdownIdle(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.dark),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillLargeLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdownLarge(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.light),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun CountdownPillLargeDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val state = WidgetStateFakes.countdownLarge(ctx)

    CountdownPillContent(
        state,
        countdown = WidgetStateFakes.countdownViews(ctx, state, WidgetColorsFakes.dark),
    )
}
