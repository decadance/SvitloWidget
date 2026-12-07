package app.svitlograf.widget.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.preview.ExperimentalGlancePreviewApi
import androidx.glance.preview.Preview
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.visibility
import app.svitlograf.R
import app.svitlograf.ui.preview.WidgetColorsFakes
import app.svitlograf.ui.preview.WidgetPreviewFrame
import app.svitlograf.ui.preview.WidgetStateFakes
import app.svitlograf.widget.LocalWidgetColors
import app.svitlograf.widget.UpcomingRow

/**
 * One line of the upcoming outages list: a dot for outages, the day, the time and the duration,
 * [verticalPaddingDp] above and below them.
 */
@Composable
fun UpcomingListRow(
    row: UpcomingRow,
    verticalPaddingDp: Float,
    modifier: GlanceModifier = GlanceModifier,
) {
    val colors = LocalWidgetColors.current

    // Glance has no margins: the outer box's bottom padding is the gap between rows.
    Box(
        modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = GlanceModifier
                .fillMaxWidth()
                .background(
                    ImageProvider(R.drawable.shape_row),
                    colorFilter = colors.row.drawableTint,
                )
                .padding(horizontal = 12.dp, vertical = verticalPaddingDp.dp),
        ) {
            Image(
                ImageProvider(R.drawable.shape_dot),
                contentDescription = null,
                colorFilter = colors.powerOff.drawableTint,
                modifier = GlanceModifier
                    .size(8.dp)
                    .visibility(row.dotVisibility),
            )

            Spacer(GlanceModifier.width(10.dp))

            Text(
                row.day,
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.width(76.dp),
            )

            Text(
                row.time,
                style = TextStyle(
                    color = colors.upcomingTime(row.outage).provider,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                ),
                maxLines = 1,
                modifier = GlanceModifier.defaultWeight(),
            )

            Text(
                row.duration,
                style = TextStyle(color = colors.onSurfaceVariant.provider, fontSize = 13.sp),
                maxLines = 1,
                modifier = GlanceModifier.padding(start = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListRowOutageLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current

    UpcomingListRow(
        WidgetStateFakes.upcoming(ctx).rows.first(),
        verticalPaddingDp = WidgetStateFakes.upcomingRowPaddingDp(ctx),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListRowOutageDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current

    UpcomingListRow(
        WidgetStateFakes.upcoming(ctx).rows.first(),
        verticalPaddingDp = WidgetStateFakes.upcomingRowPaddingDp(ctx),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListRowNoteLightPreview() = WidgetPreviewFrame(WidgetColorsFakes.light) {
    val ctx = LocalContext.current

    UpcomingListRow(
        WidgetStateFakes.upcomingNote(ctx),
        verticalPaddingDp = WidgetStateFakes.upcomingRowPaddingDp(ctx),
    )
}

@OptIn(ExperimentalGlancePreviewApi::class)
@Preview(widthDp = WidgetStateFakes.TALL_WIDTH_DP)
@Composable
private fun UpcomingListRowNoteDarkPreview() = WidgetPreviewFrame(WidgetColorsFakes.dark) {
    val ctx = LocalContext.current

    UpcomingListRow(
        WidgetStateFakes.upcomingNote(ctx),
        verticalPaddingDp = WidgetStateFakes.upcomingRowPaddingDp(ctx),
    )
}
