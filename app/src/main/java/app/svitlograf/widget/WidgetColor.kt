package app.svitlograf.widget

import androidx.annotation.ColorRes
import androidx.compose.ui.graphics.Color
import androidx.glance.ColorFilter
import androidx.glance.unit.ColorProvider

/**
 * A colour role: [provider] colours Glance text and image tints, [res] is the `@color` the same
 * role has in resources. [fixed] is set only in previews, where it also replaces the `@color` that
 * drawables and the countdown layout take from resources.
 */
class WidgetColor(
    val provider: ColorProvider,
    @ColorRes val res: Int,
    val fixed: Color? = null,
) {
    /** The tint of a `shape_*` drawable already coloured by this role: none outside previews. */
    val drawableTint: ColorFilter? get() = fixed?.let { ColorFilter.tint(ColorProvider(it)) }
}
