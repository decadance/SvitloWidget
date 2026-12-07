package app.svitlograf.widget

import android.content.Context
import android.view.View
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.svitlograf.widget.ui.WidgetScreen
import app.svitlograf.widget.ui.WidgetScreenContent
import app.svitlograf.widget.ui.WidgetTheme
import kotlinx.coroutines.runBlocking

/** Renders the Glance widget the way a launcher would, for Robolectric tests. */
@OptIn(ExperimentalGlanceRemoteViewsApi::class)
object WidgetRender {
    /**
     * The widget for [data] at [widthDp]×[heightDp], without taps, applied into a host view. Not
     * measured yet: callers measure it EXACTLY to draw it, or with an unspecified height to get the
     * height its content needs.
     */
    fun inflate(ctx: Context, data: WidgetData, widthDp: Int, heightDp: Int): View =
        inflate(ctx, widthDp, heightDp) { WidgetScreen(data, clicks = null) }

    /**
     * [inflate] for the classic widget even where the size defaults to a look (Android 12+, all
     * but the 4×1, 4×2 and 4×3 sizes), as the classic tests need it.
     */
    fun inflateClassic(ctx: Context, data: WidgetData, widthDp: Int, heightDp: Int): View =
        inflate(ctx, widthDp, heightDp) {
            val state = WidgetState.create(ctx, data, widthDp, heightDp)
            val theme = GlanceTheme.colors

            WidgetTheme(WidgetColors.load(ctx, theme)) {
                WidgetScreenContent(state, clicks = null)
            }
        }

    private fun inflate(
        ctx: Context,
        widthDp: Int,
        heightDp: Int,
        content: @Composable () -> Unit,
    ): View {
        val remoteViews = runBlocking {
            GlanceRemoteViews()
                .compose(ctx, DpSize(widthDp.dp, heightDp.dp), content = content)
                .remoteViews
        }

        return remoteViews.apply(ctx, FrameLayout(ctx))
    }
}
