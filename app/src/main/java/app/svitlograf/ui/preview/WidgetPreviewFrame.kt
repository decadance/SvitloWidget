package app.svitlograf.ui.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.background
import androidx.glance.layout.Box
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import app.svitlograf.R
import app.svitlograf.widget.WidgetColors
import app.svitlograf.widget.ui.WidgetTheme

/**
 * The widget's surface around one component, for the components' Glance previews only: the whole
 * widget's previews render `WidgetScreen` itself.
 */
@Composable
fun WidgetPreviewFrame(colors: WidgetColors, content: @Composable () -> Unit) {
    WidgetTheme(colors) {
        Box(
            GlanceModifier
                .fillMaxWidth()
                .background(
                    ImageProvider(R.drawable.shape_widget),
                    colorFilter = colors.surface.drawableTint,
                )
                .padding(16.dp),
        ) {
            content()
        }
    }
}
