package app.svitlograf.model

/** The look chosen for each size class; sizes without a choice use their default. */
data class WidgetLooks(private val chosen: Map<WidgetSizeClass, Int> = emptyMap()) {
    /** The index in [WidgetSizeClass.looks] shown at [size]. */
    fun index(size: WidgetSizeClass): Int = chosen[size]?.let(size::clamp) ?: size.defaultIndex

    fun look(size: WidgetSizeClass): WidgetLook = size.looks[index(size)]

    /** These looks with [size] set to the look at [index]. */
    fun with(size: WidgetSizeClass, index: Int): WidgetLooks =
        copy(chosen = chosen + (size to size.clamp(index)))

    /**
     * These looks with [size] set to [look] when it is one of [size]'s looks, else unchanged: a
     * widget's own choice wins over the app's, and a null or foreign one falls back to it.
     */
    fun override(size: WidgetSizeClass, look: WidgetLook?): WidgetLooks =
        look?.let(size.looks::indexOf)?.takeIf { it >= 0 }?.let { with(size, it) } ?: this
}
