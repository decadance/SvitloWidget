package app.svitlograf.widget.ui

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.layout.Column
import androidx.glance.layout.wrapContentSize
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.ui.preview.BigCountdownFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.CountdownState
import app.svitlograf.widget.CountdownViews
import app.svitlograf.widget.LocalWidgetColors

/**
 * The big countdown look's countdown: the next switch as a line of text over a large number, like
 * a clock widget's time. Without a switch time only the line shows.
 */
@Composable
fun BigCountdown(state: CountdownState, modifier: GlanceModifier = GlanceModifier) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(
            ctx,
            state.endElapsed,
            CountdownState.BIG_TEXT_SP,
            state.style,
            colors.onSurface,
        )
    }

    BigCountdownContent(state, countdown, modifier)
}

/** [countdown] is the number's chronometer; null shows the line alone. */
@Composable
private fun BigCountdownContent(
    state: CountdownState,
    countdown: RemoteViews?,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    Column(modifier) {
        Text(
            state.label,
            style = TextStyle(
                color = colors.onSurfaceVariant.provider,
                fontSize = state.textSizeSp.sp,
            ),
            maxLines = 1,
        )

        if (countdown != null) {
            AndroidRemoteViews(countdown, GlanceModifier.wrapContentSize())
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun BigCountdownLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val state = BigCountdownFakes.state(ctx)

    BigCountdownContent(
        state,
        countdown = BigCountdownFakes.views(ctx, state, WidgetColorsFakes.light),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP)
@Composable
private fun BigCountdownDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val state = BigCountdownFakes.state(ctx)

    BigCountdownContent(
        state,
        countdown = BigCountdownFakes.views(ctx, state, WidgetColorsFakes.dark),
    )
}
