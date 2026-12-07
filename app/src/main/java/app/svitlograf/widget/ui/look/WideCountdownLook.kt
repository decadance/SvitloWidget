package app.svitlograf.widget.ui.look

import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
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
import app.svitlograf.widget.ui.PowerBadge
import app.svitlograf.widget.ui.RefreshButton
import app.svitlograf.widget.ui.WidgetTheme

/**
 * The 4×2 countdown: the badge, status and address, a refresh button that runs [onRefresh], a big
 * countdown and today's bar.
 */
@Composable
fun WideCountdownLook(state: LookState, onRefresh: Action?) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurface)
    }

    WideCountdownLookContent(state, countdown, onRefresh)
}

@Composable
private fun WideCountdownLookContent(
    state: LookState,
    countdown: RemoteViews?,
    onRefresh: Action?,
) {
    val colors = LocalWidgetColors.current
    Column(
        GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(16.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier.fillMaxWidth(),
        ) {
            PowerBadge(state.power, sizeDp = 42, iconInsetDp = 10)

            Column(
                GlanceModifier
                    .defaultWeight()
                    .padding(start = 10.dp),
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
                    state.texts.subtitle,
                    style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                    maxLines = 1,
                    modifier = GlanceModifier.padding(top = 2.dp),
                )
            }

            RefreshButton(state.texts.refresh, sizeDp = 48, iconInsetDp = 12, onRefresh)
        }

        Spacer(GlanceModifier.defaultWeight())

        Text(
            state.texts.label,
            style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
            maxLines = 1,
        )

        LookCountdown(
            countdown,
            state.timer,
            idle = state.texts.time,
            color = colors.onSurface,
            modifier = GlanceModifier.padding(top = 2.dp),
        )

        Spacer(GlanceModifier.defaultWeight())

        LookBar(state.masks?.today, heightDp = 16)
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 210)
@Composable
private fun WideCountdownLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.WIDE_COUNTDOWN)

    WideCountdownLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
        onRefresh = null,
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 330, heightDp = 210)
@Composable
private fun WideCountdownLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.WIDE_COUNTDOWN)

    WideCountdownLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurface),
        onRefresh = null,
    )
}
