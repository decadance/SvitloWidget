package app.svitlograf.widget

import android.content.Context
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.svitlograf.widget.ui.WidgetScreen

/**
 * The widget as the system's "Add widget?" dialog shows it: the real widget for [WidgetData],
 * composed by Glance for a given size.
 */
object WidgetPinPreview {
    /** The widget for [data] at [size], without taps. */
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    suspend fun create(ctx: Context, data: WidgetData, size: DpSize): RemoteViews =
        GlanceRemoteViews()
            .compose(ctx, size) { WidgetScreen(data, clicks = null) }
            .remoteViews
}
