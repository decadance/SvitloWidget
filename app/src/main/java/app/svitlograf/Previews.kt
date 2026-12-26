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
    private const val PICKER_W = 340
    private const val PICKER_H = 330

    /** [w]×[h] dp: the "Add widget?" dialog's size by default; the picker shows the base widget in a 4×3 box. */
    fun views(context: Context, place: Place?, now: LocalDateTime = LocalDateTime.now(KYIV), w: Int = 300, h: Int = 220): RemoteViews {
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
        }
        return Widget.build(context, place, opts, now)
    }

    /** A preset as the picker shows it: at its own size, in its own look. */
    fun presetViews(context: Context, place: Place?, preset: Pair<Compact.Bucket, Int>, now: LocalDateTime = LocalDateTime.now(KYIV)): RemoteViews? {
        val (b, look) = preset
        val opts = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, b.previewW)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, b.previewH)
        }
        val prefs = Prefs(context)
        val region = Store.load(context)?.region(place?.region)
        return Compact.build(context, place, opts, now, region, android.os.SystemClock.elapsedRealtime(), 0, prefs) { if (it == b) look else prefs.widgetVariant(it) }
    }

    /**
     * Generated previews for the picker, one per provider (base widget and presets). The system allows only a few calls per
     * hour for each, so each is published only on a visible change and rate-limited on its own.
     */
    fun publish(context: Context, now: LocalDateTime = LocalDateTime.now(KYIV)) {
        if (Build.VERSION.SDK_INT < 35) return
        runCatching {
            val ctx = context.localized()
            val prefs = Prefs(ctx)
            val place = prefs.place(prefs.selectedPlace) ?: return
            if (!place.configured) return
            val region = Store.load(ctx)?.region(place.region) ?: return
            val snap = prefs.displaySnapshot(region, place.group, now)
            // An app update clears generated previews: a new build (version or install time) republishes at once.
            val build = "${BuildConfig.VERSION_CODE}-" + runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime }.getOrDefault(0L)
            val sig = listOf(build, Glass.enabled(ctx), "${PICKER_W}x$PICKER_H", place.id, place.name, place.group, ctx.lang(), snap.power, snap.warning?.short, snap.today?.signature, snap.tomorrow?.signature)
                .joinToString("|")
            val mgr = ctx.getSystemService(AppWidgetManager::class.java)
            Widget.providers.filterNot { it in Widget.hidden }.forEach { cls ->
                runCatching {
                    val preset = Widget.presetOf(cls)
                    val kind = V2Widgets.kindOfClass(cls)
                    val key = if (preset == null && kind == null) "" else "_" + cls.simpleName
                    val fullSig = sig + "|" + Compact.Bucket.values().joinToString(",") { prefs.widgetVariant(it).toString() }
                    val last = prefs.previewSig(key)
                    if (fullSig == last) return@runCatching
                    val newBuild = last?.substringBefore('|') != build
                    if (!newBuild && System.currentTimeMillis() - prefs.previewAt(key) < MIN_GAP_MS) return@runCatching
                    val views = when {
                        kind != null -> V2Widgets.preview(ctx, place, kind, now)
                        preset == null -> views(ctx, place, now, PICKER_W, PICKER_H)
                        else -> presetViews(ctx, place, preset, now) ?: return@runCatching
                    }
                    val ok = mgr.setWidgetPreview(
                        ComponentName(ctx, cls),
                        AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD,
                        views,
                    )
                    // Rate-limited calls return false: keep the old signature, so the next call tries again.
                    if (ok) prefs.setPreview(key, fullSig, System.currentTimeMillis())
                }
            }
        }
    }
}
