package app.svitlograf.storage

import app.svitlograf.model.WidgetLooks
import app.svitlograf.model.WidgetSizeClass
import com.russhwolf.settings.Settings

/** What was published as a provider's picker preview, and when. */
data class PublishedPreview(val signature: String, val atMs: Long)

/**
 * The widget looks and generated previews the preferences hold. The key names are upstream's
 * (`look_<size>`, `ws_<widgetId>_<size>`, `preview_sig<provider>`, …) and must not change:
 * installs updated from upstream keep their choices.
 */
class WidgetStorage(private val settings: Settings) {
    private companion object {
        const val LOOK_PREFIX = "look_"
        const val WIDGET_PREFIX = "ws_"
        const val LEGACY_BIG = "big"
        const val SEEDED = "seeded"
        const val PREVIEW_SIGNATURE = "preview_sig"
        const val PREVIEW_AT = "preview_at"
    }

    /** The look index chosen for [size] in the app, for widgets without a choice of their own. */
    fun appLook(size: WidgetSizeClass): Int =
        size.clamp(settings.getInt("$LOOK_PREFIX${size.key}", size.defaultIndex))

    fun setAppLook(size: WidgetSizeClass, index: Int) =
        settings.putInt("$LOOK_PREFIX${size.key}", size.clamp(index))

    /**
     * One widget's own look index at [size], or null to follow the app. Earlier builds kept the
     * 4×3+ look under "big".
     */
    fun widgetLook(widgetId: Int, size: WidgetSizeClass): Int? {
        val key = widgetKey(widgetId, size.key).takeIf { settings.hasKey(it) }
            ?: widgetKey(widgetId, LEGACY_BIG).takeIf {
                size == WidgetSizeClass.S43 && settings.hasKey(it)
            }

        return key?.let { size.clamp(settings.getInt(it, 0)) }
    }

    /** Sets a widget's own look at [size]; null goes back to the app's choice. */
    fun setWidgetLook(widgetId: Int, size: WidgetSizeClass, index: Int?) {
        if (size == WidgetSizeClass.S43) settings.remove(widgetKey(widgetId, LEGACY_BIG))

        if (index == null) {
            settings.remove(widgetKey(widgetId, size.key))
        } else {
            settings.putInt(widgetKey(widgetId, size.key), size.clamp(index))
        }
    }

    /**
     * The looks a widget shows: its own choice per size, else the app's. Without [widgetId], the
     * app's.
     */
    fun looks(widgetId: Int? = null): WidgetLooks =
        WidgetSizeClass.entries.fold(WidgetLooks()) { looks, size ->
            val own = widgetId?.let { widgetLook(it, size) }

            looks.with(size, own ?: appLook(size))
        }

    /**
     * Gives a widget added from a picker preset the preset's look at [size], once. Returns whether
     * it did, false when the widget was seeded before.
     */
    fun seedPreset(widgetId: Int, size: WidgetSizeClass, index: Int): Boolean {
        if (settings.hasKey(widgetKey(widgetId, SEEDED))) return false

        if (widgetLook(widgetId, size) == null) setWidgetLook(widgetId, size, index)
        markSeeded(widgetId)

        return true
    }

    /** Marks a widget as having taken its look, so a preset doesn't override it later. */
    fun markSeeded(widgetId: Int) = settings.putBoolean(widgetKey(widgetId, SEEDED), true)

    /** Forgets every choice of a removed widget. */
    fun forget(widgetId: Int) {
        val prefix = "$WIDGET_PREFIX${widgetId}_"

        settings.keys.filter { it.startsWith(prefix) }.forEach { settings.remove(it) }
    }

    /**
     * The generated picker preview last published for a provider. [providerKey] is "" for the base
     * widget and "_" plus the receiver's simple name for presets.
     */
    fun publishedPreview(providerKey: String): PublishedPreview? {
        val signature = settings.getStringOrNull("$PREVIEW_SIGNATURE$providerKey") ?: return null

        return PublishedPreview(signature, settings.getLong("$PREVIEW_AT$providerKey", 0))
    }

    fun setPublishedPreview(providerKey: String, preview: PublishedPreview) {
        settings.putString("$PREVIEW_SIGNATURE$providerKey", preview.signature)
        settings.putLong("$PREVIEW_AT$providerKey", preview.atMs)
    }

    private fun widgetKey(widgetId: Int, suffix: String) = "$WIDGET_PREFIX${widgetId}_$suffix"
}
