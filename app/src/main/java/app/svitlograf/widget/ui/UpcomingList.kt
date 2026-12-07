package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.UpcomingState

/** The upcoming outages list of tall widgets: a title over one [UpcomingListRow] per row. */
@Composable
fun UpcomingList(state: UpcomingState, modifier: GlanceModifier = GlanceModifier) {
    val colors = LocalWidgetColors.current

    Column(modifier.fillMaxWidth()) {
        Text(
            state.title,
            style = TextStyle(
                color = colors.onSurfaceVariant.provider,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )

        Column(
            GlanceModifier
                .fillMaxWidth()
                .padding(top = 6.dp),
        ) {
            state.rows.forEach { row -> UpcomingListRow(row, state.rowVerticalPaddingDp) }
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListOutagesLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    UpcomingList(WidgetStateFakes.upcoming(LocalContext.current))
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListOutagesDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    UpcomingList(WidgetStateFakes.upcoming(LocalContext.current))
}
