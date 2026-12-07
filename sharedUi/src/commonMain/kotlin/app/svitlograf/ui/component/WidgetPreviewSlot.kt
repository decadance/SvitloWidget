package app.svitlograf.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Renders the selected address's home-screen widget, at the preview's size class when it has
 * one. The app provides it; previews and platforms without widgets get a same-size placeholder.
 */
val LocalWidgetPreview =
    staticCompositionLocalOf<@Composable (WidgetPreviewState, Modifier) -> Unit> {
        { preview, modifier ->
            val sizeClass = preview.sizeClass
            val sizing = if (sizeClass == null) {
                Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            } else {
                Modifier.requiredSize(sizeClass.previewWidthDp.dp, sizeClass.previewHeightDp.dp)
            }

            Box(
                modifier
                    .then(sizing)
                    .background(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(24.dp),
                    )
            )
        }
    }
