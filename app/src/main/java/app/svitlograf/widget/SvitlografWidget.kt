package app.svitlograf.widget

import android.content.Context
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.PreviewSizeMode
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.currentState
import app.svitlograf.widget.ui.WidgetScreen

/**
 * The home-screen widget, composed once for every size the launcher reports. All the widget
 * providers share this class; [preset] is the provider it is created for and matters only to
 * the generated picker preview, as a placed widget finds its preset from its provider.
 */
class SvitlografWidget(private val preset: WidgetPreset? = null) : GlanceAppWidget() {
    companion object {
        /**
         * The base widget's picker preview size, 4×3+ cells like upstream's: the size class
         * whose default look is the classic widget (smaller ones would show a compact look).
         */
        private val PREVIEW_SIZES = setOf(DpSize(340.dp, 330.dp))
    }

    override val sizeMode: SizeMode = SizeMode.Exact

    override val previewSizeMode: PreviewSizeMode =
        SizeMode.Responsive(preset?.let { setOf(previewSize(it)) } ?: PREVIEW_SIZES)

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val widgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)

        provideContent {
            // An update during a running session only recomposes, without calling provideGlance
            // again, so the data is reloaded whenever WidgetUpdater bumps the revision.
            val revision = currentState(WidgetUpdater.REVISION)
            val data = remember(revision) { WidgetData.load(context, widgetId) }
            val clicks = remember(data) { WidgetClicks.create(context, data.place?.id, widgetId) }

            WidgetScreen(data, clicks)
        }
    }

    /**
     * The widget picker's generated preview (Android 15+, published by WidgetPreviewPublisher):
     * the selected address (the demo until one is set up), in the preset's look, in the app's
     * language and with the launcher's colours.
     */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        val data = WidgetData.forPicker(context, preset)

        provideContent { WidgetScreen(data, clicks = null) }
    }

    private fun previewSize(preset: WidgetPreset) = DpSize(
        preset.sizeClass.previewWidthDp.dp,
        preset.sizeClass.previewHeightDp.dp,
    )
}
