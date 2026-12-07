package app.svitlograf.apple

import app.svitlograf.model.WidgetSizeClass

/**
 * The WidgetKit families that show looks, with the size class whose looks each one offers: the
 * owner's pick, so Small has the 2×2 looks and the Lock Screen widgets the 1×1 and 2×1 ones.
 * Declared in picker order.
 */
enum class AppleWidgetFamily(val sizeClass: WidgetSizeClass) {
    SMALL(WidgetSizeClass.S22),
    MEDIUM(WidgetSizeClass.S42),
    LARGE(WidgetSizeClass.S43),
    LOCK_CIRCLE(WidgetSizeClass.S11),
    LOCK_RECTANGLE(WidgetSizeClass.S21);

    companion object {
        /** The family that offers [size]'s looks; null for a size iOS has no widget for. */
        fun of(size: WidgetSizeClass): AppleWidgetFamily? =
            entries.firstOrNull { it.sizeClass == size }
    }
}
