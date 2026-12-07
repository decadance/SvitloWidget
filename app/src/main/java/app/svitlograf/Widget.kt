package app.svitlograf

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import app.svitlograf.alarm.AlarmScheduler
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.sync.SyncScheduler
import app.svitlograf.widget.SvitlografWidget
import app.svitlograf.widget.WidgetPreset
import app.svitlograf.widget.WidgetPreviewPublisher
import app.svitlograf.widget.WidgetUpdater

/**
 * The home-screen widget's receiver; Glance renders [SvitlografWidget] for it. The picker's
 * ready-made widgets are subclasses (WidgetPresets.kt) that differ only in [preset].
 */
open class Widget(preset: WidgetPreset? = null) : GlanceAppWidgetReceiver() {
    companion object {
        const val ACTION_REFRESH = "app.svitlograf.REFRESH"
        const val ACTION_PINNED = "app.svitlograf.PINNED"
        const val EXTRA_PLACE = "place"

        /** The size class of the look a pinned widget was added with ([WidgetSizeClass.key]). */
        const val EXTRA_SIZE = "look_bucket"

        /** The look index a pinned widget was added with. */
        const val EXTRA_LOOK = "look"
    }

    override val glanceAppWidget = SvitlografWidget(preset)

    override fun onUpdate(ctx: Context, widgetManager: AppWidgetManager, widgetIds: IntArray) {
        super.onUpdate(ctx, widgetManager, widgetIds)

        // Super alone would recompose a running session with stale data: only the revision bump
        // makes SvitlografWidget reload. Super already holds goAsync(), so there's none to pass.
        WidgetUpdater.update(ctx, widgetIds)
        SyncScheduler.schedulePeriodic(ctx)
        AlarmScheduler.reschedule(ctx)
    }

    override fun onDeleted(ctx: Context, widgetIds: IntArray) {
        super.onDeleted(ctx, widgetIds)

        val prefs = PreferenceStorage(ctx)
        widgetIds.forEach { prefs.unbindWidget(it) }
    }

    override fun onEnabled(ctx: Context) {
        super.onEnabled(ctx)

        SyncScheduler.schedulePeriodic(ctx)
        SyncScheduler.now(ctx)
        WidgetPreviewPublisher.refresh(ctx)
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> {
                SyncScheduler.now(ctx)
                WidgetUpdater.updateAll(ctx, goAsync())
            }
            ACTION_PINNED -> bindPinnedWidget(ctx, intent)
            // The picker's previews are made for one app version and language.
            Intent.ACTION_MY_PACKAGE_REPLACED -> WidgetPreviewPublisher.refresh(ctx, goAsync())
            Intent.ACTION_LOCALE_CHANGED -> {
                WidgetUpdater.updateAll(ctx, goAsync())
                WidgetPreviewPublisher.refresh(ctx)
            }
            else -> super.onReceive(ctx, intent)
        }
    }

    /**
     * Result of requestPinAppWidget from the app: binds the new widget to the chosen address and
     * gives it the look it was added with. Redraws only when something changed.
     */
    private fun bindPinnedWidget(ctx: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return

        val prefs = PreferenceStorage(ctx)
        val placeId = intent.getIntExtra(EXTRA_PLACE, -1)
        var changed = false

        // The launcher may also show the config screen; whatever was picked there wins.
        if (placeId > 0 && !prefs.isBound(widgetId)) {
            prefs.bindWidget(widgetId, placeId)
            changed = true
        }

        changed = pinLook(prefs, widgetId, intent) || changed

        if (changed) WidgetUpdater.update(ctx, widgetId, goAsync())
    }

    /** Stores the look a pinned widget was added with; whether that changed what it shows. */
    private fun pinLook(prefs: PreferenceStorage, widgetId: Int, intent: Intent): Boolean {
        val size = intent.getStringExtra(EXTRA_SIZE)?.let(WidgetSizeClass::fromKey) ?: return false
        val look = intent.getIntExtra(EXTRA_LOOK, -1).takeIf { it >= 0 } ?: return false

        val changed = prefs.widgets.widgetLook(widgetId, size) != look
        prefs.widgets.setWidgetLook(widgetId, size, look)
        prefs.widgets.markSeeded(widgetId)

        return changed
    }
}
