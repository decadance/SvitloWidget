package app.svitlograf.ui.island

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import app.svitlograf.apple.AppleWidgetFamily
import app.svitlograf.ui.component.WidgetPreviewState
import app.svitlograf.ui.status.StatusInput
import app.svitlograf.ui.status.StatusState

/**
 * The widget preview on iOS: the status card, or for a [preview] at a size the real WidgetKit
 * look of that size.
 */
@Composable
internal fun WidgetPreviewIsland(preview: WidgetPreviewState, modifier: Modifier) {
    val size = preview.sizeClass
    val family = size?.let(AppleWidgetFamily::of)
    val state = remember(preview) { StatusState.create(StatusInput.from(preview)) }

    if (size == null || family == null) {
        NativeIsland(
            spec = state,
            make = { components, sizing -> components.statusCard(state, sizing) },
            modifier = modifier.fillMaxWidth(),
        )
    } else {
        // Compose can't scale an interop view: SwiftUI scales the look into the stage it is given.
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val spec = LookPreviewSpec(
                state = state,
                family = family,
                look = preview.looks.look(size),
                stageWidth = maxWidth.value.toDouble(),
                stageHeight = maxHeight.value.toDouble(),
            )

            NativeIsland(
                spec = spec,
                make = { components, sizing -> components.lookPreview(spec, sizing) },
                interactive = false,
            )
        }
    }
}
