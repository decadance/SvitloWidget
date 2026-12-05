package app.svitlograf

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.widget.RemoteViews
import java.time.LocalDateTime

/** The widget as it looks for the current address: in the widget picker (Android 15+) and in the "Add widget?" dialog. */
object Previews {
    private const val MIN_GAP_MS = 20 * 60_000L

    fun views(context: Context, place: Place?, now: LocalDateTime = LocalDateTime.now(KYIV)): RemoteViews {
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220)
        }
        return Widget.build(context, place, opts, now)
    }

    /** Generated preview for the picker. The system allows only a few calls per hour, so publish only on visible changes. */
    fun publish(context: Context, now: LocalDateTime = LocalDateTime.now(KYIV)) {
        if (Build.VERSION.SDK_INT < 35) return
        runCatching {
            val ctx = context.localized()
            val prefs = Prefs(ctx)
            val place = prefs.place(prefs.selectedPlace) ?: return
            if (!place.configured) return
            val region = Store.load(ctx)?.region(place.region) ?: return
            val snap = Snapshot.build(region, place.group, now)
            val sig = listOf(place.id, place.name, place.group, ctx.lang(), snap.power, snap.today?.signature, snap.tomorrow?.signature)
                .joinToString("|")
            if (sig == prefs.previewSig || System.currentTimeMillis() - prefs.previewAt < MIN_GAP_MS) return
            val ok = ctx.getSystemService(AppWidgetManager::class.java).setWidgetPreview(
                ComponentName(ctx, Widget::class.java),
                AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD,
                views(ctx, place, now),
            )
            if (ok) { prefs.previewSig = sig; prefs.previewAt = System.currentTimeMillis() }
        }
    }
}
