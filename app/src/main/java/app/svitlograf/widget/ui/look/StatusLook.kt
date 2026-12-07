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
import app.svitlograf.widget.ui.WidgetTheme

/** The 2×1 status: the badge, the status, and the next switch with its countdown. */
@Composable
fun StatusLook(state: LookState) {
    val ctx = LocalContext.current
    val colors = LocalWidgetColors.current

    val countdown = remember(ctx, state, colors) {
        CountdownViews.create(ctx, state.timer, colors.onSurfaceVariant)
    }

    StatusLookContent(state, countdown)
}

@Composable
private fun StatusLookContent(state: LookState, countdown: RemoteViews?) {
    val colors = LocalWidgetColors.current

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.shape_widget),
                colorFilter = colors.surface.drawableTint,
            )
            .padding(horizontal = 14.dp),
    ) {
        PowerBadge(state.power, sizeDp = 44, iconInsetDp = 10)

        Column(
            GlanceModifier
                .defaultWeight()
                .padding(start = 10.dp),
        ) {
            Text(
                state.texts.status,
                style = TextStyle(
                    color = colors.onSurface.provider,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
            )

            Row(GlanceModifier.padding(top = 3.dp)) {
                Text(
                    state.texts.until,
                    style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                    maxLines = 1,
                )

                LookCountdown(
                    countdown,
                    state.timer,
                    idle = null,
                    color = colors.onSurfaceVariant,
                    modifier = GlanceModifier.padding(start = 4.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun StatusLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.light
    val state = LookStateFakes.powerOn(ctx, WidgetLook.STATUS)

    StatusLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurfaceVariant),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 100)
@Composable
private fun StatusLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current
    val colors = WidgetColorsFakes.dark
    val state = LookStateFakes.powerOff(ctx, WidgetLook.STATUS)

    StatusLookContent(
        state,
        countdown = LookStateFakes.timerViews(ctx, state, colors.onSurfaceVariant),
    )
}
