package app.svitlograf.widget.ui

import android.appwidget.AppWidgetManager
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.LocalAppWidgetOptions
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.R
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.WidgetClicks
import app.svitlograf.widget.WidgetColors
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetPlan
import app.svitlograf.widget.WidgetState
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.look.CompactLook

/**
 * The whole widget for [data] at the size being composed: a look on Android 12+ where the size's
 * chosen look isn't classic, the classic widget otherwise. Without [clicks] it ignores taps.
 */
@Composable
fun WidgetScreen(data: WidgetData, clicks: WidgetClicks?) {
    val ctx = LocalContext.current
    val size = LocalSize.current

    val widthDp = size.width.value.toInt()
    val heightDp = size.height.value.toInt()

    // The look is chosen for the widget's portrait size, as upstream does, so a rotated home
    // screen or a foldable keeps it. The options follow a resize inside a running session.
    val options = LocalAppWidgetOptions.current
    val sizeClass = remember(options) { portraitSizeClass(options) }

    // A look draws the size on Android 12+; the classic widget draws it otherwise.
    val look = remember(ctx, data, size, sizeClass) {
        LookState.create(ctx, data, widthDp, heightDp, sizeClass)
    }
    val state = remember(ctx, data, size, sizeClass) {
        if (look == null) WidgetState.create(ctx, data, widthDp, heightDp, sizeClass) else null
    }
    val theme = GlanceTheme.colors
    val colors = remember(ctx, theme) { WidgetColors.load(ctx, theme) }

    WidgetTheme(colors) {
        when {
            look != null -> CompactLook(look, clicks)
            state != null -> WidgetScreenContent(state, clicks)
        }
    }
}

/** The size class of the launcher's portrait size; null when it doesn't tell (previews). */
private fun portraitSizeClass(options: Bundle): WidgetSizeClass? {
    val width = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val height = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)

    return if (width > 0 && height > 0) WidgetSizeClass.of(width, height) else null
}

/** The classic widget; internal so the tests can draw it where a look would take its size. */
@Composable
internal fun WidgetScreenContent(state: WidgetState, clicks: WidgetClicks?) {
    val colors = LocalWidgetColors.current
    val modifier = GlanceModifier
        .fillMaxSize()
        .background(
            ImageProvider(R.drawable.shape_widget),
            colorFilter = colors.surface.drawableTint,
        )
        .padding(16.dp)

    Column(clicks?.let { modifier.clickable(it.open) } ?: modifier) {
        WidgetHeader(state.header, clicks?.refresh)

        state.countdown?.let { countdown ->
            if (countdown.big) {
                BigCountdown(countdown, modifier = GlanceModifier.padding(top = 10.dp))
            } else {
                CountdownPill(countdown, modifier = GlanceModifier.padding(top = 10.dp))
            }
        }

        state.emergencyBanner?.let { banner ->
            Text(
                banner,
                style = TextStyle(
                    color = colors.error.provider,
                    fontSize = WidgetPlan.LINE_TEXT_SP.sp,
                ),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
            )
        }

        state.timeline?.let { timeline ->
            PowerTimeline(timeline, modifier = GlanceModifier.padding(top = 10.dp))
        }

        state.intervals?.let { intervals ->
            Text(
                intervals,
                style = TextStyle(
                    color = colors.onSurfaceVariant.provider,
                    fontSize = WidgetPlan.LINE_TEXT_SP.sp,
                ),
                modifier = GlanceModifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
            )
        }

        state.upcoming?.let { upcoming ->
            // Pushes the list to the bottom of very tall widgets.
            Spacer(GlanceModifier.defaultWeight())

            UpcomingList(upcoming, modifier = GlanceModifier.padding(top = 12.dp))
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenMediumLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    WidgetScreenContent(WidgetStateFakes.medium(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenMediumDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    WidgetScreenContent(WidgetStateFakes.medium(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MINI_WIDTH_DP, heightDp = WidgetStateFakes.MINI_HEIGHT_DP)
@Composable
private fun WidgetScreenMiniLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    WidgetScreenContent(WidgetStateFakes.mini(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MINI_WIDTH_DP, heightDp = WidgetStateFakes.MINI_HEIGHT_DP)
@Composable
private fun WidgetScreenMiniDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    WidgetScreenContent(WidgetStateFakes.mini(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP, heightDp = WidgetStateFakes.TALL_HEIGHT_DP)
@Composable
private fun WidgetScreenTallLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    WidgetScreenContent(WidgetStateFakes.tall(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP, heightDp = WidgetStateFakes.TALL_HEIGHT_DP)
@Composable
private fun WidgetScreenTallDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    WidgetScreenContent(WidgetStateFakes.tall(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenEmergencyLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    WidgetScreenContent(WidgetStateFakes.emergency(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenEmergencyDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    WidgetScreenContent(WidgetStateFakes.emergency(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenNotSetLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    WidgetScreenContent(WidgetStateFakes.notSet(LocalContext.current), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.MEDIUM_WIDTH_DP, heightDp = WidgetStateFakes.MEDIUM_HEIGHT_DP)
@Composable
private fun WidgetScreenNotSetDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    WidgetScreenContent(WidgetStateFakes.notSet(LocalContext.current), clicks = null)
}
