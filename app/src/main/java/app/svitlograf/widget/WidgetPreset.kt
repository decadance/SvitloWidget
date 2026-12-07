package app.svitlograf.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import app.svitlograf.Widget
import app.svitlograf.WidgetBar
import app.svitlograf.WidgetColumn
import app.svitlograf.WidgetCountdown
import app.svitlograf.WidgetDial
import app.svitlograf.WidgetGlance
import app.svitlograf.WidgetPill
import app.svitlograf.WidgetRing
import app.svitlograf.WidgetShape
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.PreferenceStorage

/**
 * A ready-made widget in the system picker: the same widget as [Widget], added at a size and look
 * of its own. The widget keeps the look it was added with in its own choices, so the preset only
 * matters when it is placed (and for its generated picker preview).
 */
enum class WidgetPreset(val sizeClass: WidgetSizeClass, val lookIndex: Int) {
    COUNTDOWN(WidgetSizeClass.S22, 1),
    DIAL(WidgetSizeClass.S22, 0),
    SHAPE(WidgetSizeClass.S11, 0),
    RING(WidgetSizeClass.S11, 1),
    PILL(WidgetSizeClass.S21, 2),
    COLUMN(WidgetSizeClass.S12, 1),
    BAR(WidgetSizeClass.S41, 0),
    GLANCE(WidgetSizeClass.S41, 1);

    /** The receiver of this preset; the manifest's class names never change. */
    val receiver: Class<out Widget>
        get() = when (this) {
            COUNTDOWN -> WidgetCountdown::class.java
            DIAL -> WidgetDial::class.java
            SHAPE -> WidgetShape::class.java
            RING -> WidgetRing::class.java
            PILL -> WidgetPill::class.java
            COLUMN -> WidgetColumn::class.java
            BAR -> WidgetBar::class.java
            GLANCE -> WidgetGlance::class.java
        }

    /** Tells this provider's published preview from the others' in the preferences. */
    val providerKey: String get() = "_${receiver.simpleName}"

    companion object {
        /** Every widget provider: the base widget, then the presets. */
        val receivers: List<Class<out Widget>> =
            listOf(Widget::class.java) + entries.map { it.receiver }

        fun of(className: String): WidgetPreset? =
            entries.firstOrNull { it.receiver.name == className }

        /** The preset a placed widget was added from; null for the base widget. */
        fun forWidget(ctx: Context, widgetId: Int): WidgetPreset? {
            val className = runCatching {
                AppWidgetManager.getInstance(ctx).getAppWidgetInfo(widgetId)?.provider?.className
            }.getOrNull()

            return className?.let(::of)
        }

        /**
         * The receiver to pin for a look: the preset with exactly that look, else any preset of
         * that size, else the base widget.
         */
        fun forPin(size: WidgetSizeClass, lookIndex: Int): Class<out Widget> {
            val ofSize = entries.filter { it.sizeClass == size }

            return (ofSize.firstOrNull { it.lookIndex == lookIndex } ?: ofSize.firstOrNull())
                ?.receiver
                ?: Widget::class.java
        }

        /** Gives a widget added from a preset the preset's look, once. */
        fun seed(ctx: Context, prefs: PreferenceStorage, widgetId: Int) {
            forWidget(ctx, widgetId)?.let {
                prefs.widgets.seedPreset(widgetId, it.sizeClass, it.lookIndex)
            }
        }
    }
}
