package app.svitlograf.widget

import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.IOException

/**
 * Re-renders placed widgets with fresh data. Each update bumps [REVISION] in the widget's Glance
 * state, which makes [SvitlografWidget] load its data again.
 */
object WidgetUpdater {
    /** Changes on every update; [SvitlografWidget] reloads its data when it does. */
    val REVISION: Preferences.Key<Long> = longPreferencesKey("revision")

    /**
     * Updates every placed widget in the background. A receiver passes its [pending] result
     * (`goAsync()`), finished once the widgets are updated; null when it has none.
     */
    fun updateAll(ctx: Context, pending: BroadcastReceiver.PendingResult? = null) =
        launch(pending) { updateAllNow(ctx) }

    /** Updates the widget [widgetId] in the background, like [updateAll]. */
    fun update(ctx: Context, widgetId: Int, pending: BroadcastReceiver.PendingResult? = null) =
        update(ctx, intArrayOf(widgetId), pending)

    /** Updates the widgets [widgetIds] in the background, like [updateAll]. */
    fun update(
        ctx: Context,
        widgetIds: IntArray,
        pending: BroadcastReceiver.PendingResult? = null,
    ) = launch(pending) { widgetIds.forEach { updateNow(ctx, it) } }

    /** Updates every placed widget and returns when done; for callers off the main thread. */
    suspend fun updateAllNow(ctx: Context) {
        val widgetManager = AppWidgetManager.getInstance(ctx)

        WidgetPreset.receivers
            .flatMap { widgetManager.getAppWidgetIds(ComponentName(ctx, it)).asList() }
            .forEach { updateNow(ctx, it) }
    }

    private const val TAG = "WidgetUpdater"

    // Outlives the receivers and screens that start an update, so leaving them doesn't cancel it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val widget = SvitlografWidget()

    private fun launch(pending: BroadcastReceiver.PendingResult?, block: suspend () -> Unit) {
        scope.launch {
            try {
                block()
            } finally {
                pending?.finish()
            }
        }
    }

    private suspend fun updateNow(ctx: Context, widgetId: Int) {
        try {
            render(ctx, GlanceAppWidgetManager(ctx).getGlanceIdBy(widgetId))
        } catch (error: IllegalArgumentException) {
            // The widget was removed before the update ran.
            Log.w(TAG, "No widget $widgetId", error)
        }
    }

    private suspend fun render(ctx: Context, glanceId: GlanceId) {
        try {
            updateAppWidgetState(ctx, glanceId) { it[REVISION] = (it[REVISION] ?: 0L) + 1 }
        } catch (error: IOException) {
            // A new session loads fresh data anyway; only a running one misses this update.
            Log.w(TAG, "Widget state not saved", error)
        }

        widget.update(ctx, glanceId)
    }
}
