package app.svitlograf.widget.ui.look

import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxSize
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import app.svitlograf.model.WidgetLook
import app.svitlograf.ui.preview.LookStateFakes
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.widget.WidgetClicks
import app.svitlograf.widget.look.LookState
import app.svitlograf.widget.ui.WidgetTheme

/**
 * The look [state] chooses, filling the widget: the Material 3 layouts of Android 12+. Without
 * [clicks] it ignores taps; with them a tap opens the app and WIDE_COUNTDOWN's refresh button
 * reloads the schedule.
 */
@Composable
fun CompactLook(state: LookState, clicks: WidgetClicks?) {
    val modifier = GlanceModifier.fillMaxSize()

    Box(clicks?.let { modifier.clickable(it.open) } ?: modifier) {
        when (state.look) {
            WidgetLook.SHAPE -> ShapeLook(state)
            WidgetLook.RING -> RingLook(state)
            WidgetLook.TIME -> TimeLook(state)
            WidgetLook.STATUS -> StatusLook(state)
            WidgetLook.COUNTDOWN_BAR -> CountdownBarLook(state)
            WidgetLook.PILL -> PillLook(state)
            WidgetLook.DAY -> DayLook(state)
            WidgetLook.COLUMN -> ColumnLook(state)
            WidgetLook.DIAL -> DialLook(state)
            WidgetLook.COUNTDOWN -> CountdownLook(state)
            WidgetLook.TWO_DAYS -> TwoDaysLook(state)
            WidgetLook.BAR -> BarLook(state)
            WidgetLook.NO_BACKGROUND -> NoBackgroundLook(state)
            WidgetLook.WIDE_COUNTDOWN -> WideCountdownLook(state, clicks?.refresh)
            WidgetLook.WIDE_DIAL -> WideDialLook(state)
            // The classic looks never reach here: they have no LookState.
            WidgetLook.CLASSIC, WidgetLook.BIG_COUNTDOWN, WidgetLook.COUNTDOWN_PILL -> Unit
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 210)
@Composable
private fun CompactLookLightPreview() = WidgetTheme(WidgetColorsFakes.light) {
    CompactLook(LookStateFakes.powerOn(LocalContext.current, WidgetLook.COUNTDOWN), clicks = null)
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = 210, heightDp = 210)
@Composable
private fun CompactLookDarkPreview() = WidgetTheme(WidgetColorsFakes.dark) {
    CompactLook(LookStateFakes.powerOff(LocalContext.current, WidgetLook.COUNTDOWN), clicks = null)
}
