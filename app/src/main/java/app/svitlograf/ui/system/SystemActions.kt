package app.svitlograf.ui.system

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.os.bundleOf
import androidx.lifecycle.lifecycleScope
import app.svitlograf.BuildConfig
import app.svitlograf.Widget
import app.svitlograf.localization.LanguageManager
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.FeedStorage
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.widget.WidgetData
import app.svitlograf.widget.WidgetPinPreview
import app.svitlograf.widget.WidgetPreset
import kotlinx.coroutines.launch

fun Activity.openNotificationSettings() {
    tryStartActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
    )
}

fun Activity.openExactAlarmSettings() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        tryStartActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, "package:$packageName".toUri())
        )
    }
}

// BatteryLife: the direct exemption dialog is only allowed outside Google Play; the Play build
// opens the system list.
@SuppressLint("BatteryLife")
fun Activity.requestBatteryExemption() {
    val directRequest = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        "package:$packageName".toUri()
    )
    if (BuildConfig.DIRECT_BATTERY_REQUEST && tryStartActivity(directRequest)) return

    tryStartActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
}

fun Activity.openPrivacy() {
    tryStartActivity(Intent(Intent.ACTION_VIEW, PRIVACY_URL.toUri()))
}

/**
 * Asks the launcher to pin a widget of the address [placeId]: at [size] in the look at
 * [lookIndex] when they are given, else the base widget. The dialog shows the widget with the
 * address's real data. False when the launcher can't pin, so the user has to add it by hand.
 */
fun ComponentActivity.pinWidget(placeId: Int, size: WidgetSizeClass?, lookIndex: Int?): Boolean {
    val widgetManager = getSystemService(AppWidgetManager::class.java)
    if (!widgetManager.isRequestPinAppWidgetSupported) return false

    val look = size?.let { PinnedLook(it, lookIndex ?: it.defaultIndex) }
    val receiver = look?.let { WidgetPreset.forPin(it.size, it.index) } ?: Widget::class.java
    val callback = pinnedWidgetCallback(placeId, look)

    lifecycleScope.launch {
        // Pinning without a preview is better than not pinning at all.
        val preview = runCatching { pinPreview(placeId, look) }.getOrNull()
        val options = preview?.let { bundleOf(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW to it) }

        widgetManager.requestPinAppWidget(
            ComponentName(this@pinWidget, receiver),
            options,
            callback,
        )
    }

    return true
}

/** A size and the index of the look to pin at it. */
private data class PinnedLook(val size: WidgetSizeClass, val index: Int)

private const val PRIVACY_URL = "https://beta.decadance.me/svitlograf/privacy.html"

/** The pin dialog's preview of the base widget, dp. */
private const val BASE_PREVIEW_WIDTH = 300
private const val BASE_PREVIEW_HEIGHT = 220

/** Request codes of looks start here, clear of the address ids the base widget uses. */
private const val LOOK_REQUEST_BASE = 2000
private const val LOOKS_PER_SIZE = 10

/** Starts [intent]; false when no app handles it or the system refuses to start it. */
private fun Activity.tryStartActivity(intent: Intent): Boolean =
    try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }

/**
 * The widget as the pin dialog shows it: the address's real schedule, the app's looks with [look]
 * at its size, at that size (a generic one for the base widget).
 */
private suspend fun Context.pinPreview(placeId: Int, look: PinnedLook?): RemoteViews {
    val prefs = PreferenceStorage(this)
    val place = prefs.place(placeId)
    val region = FeedStorage(this).load()?.region(place?.region)
    val looks = prefs.widgets.looks().let { appLooks ->
        look?.let { appLooks.with(it.size, it.index) } ?: appLooks
    }
    val data = WidgetData.from(prefs, place, region, LanguageManager.selected(this), looks = looks)
    val size = look?.size?.let { DpSize(it.previewWidthDp.dp, it.previewHeightDp.dp) }
        ?: DpSize(BASE_PREVIEW_WIDTH.dp, BASE_PREVIEW_HEIGHT.dp)

    return WidgetPinPreview.create(applicationContext, data, size)
}

/** The system adds the new widget id to this broadcast, so it must be mutable. */
private fun Activity.pinnedWidgetCallback(placeId: Int, look: PinnedLook?): PendingIntent {
    val intent = Intent(this, Widget::class.java)
        .setAction(Widget.ACTION_PINNED)
        .putExtra(Widget.EXTRA_PLACE, placeId)
    val mutableFlag =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0

    look?.let {
        intent
            .putExtra(Widget.EXTRA_SIZE, it.size.key)
            .putExtra(Widget.EXTRA_LOOK, it.index)
    }

    return PendingIntent.getBroadcast(
        this,
        look?.let { LOOK_REQUEST_BASE + it.size.ordinal * LOOKS_PER_SIZE + it.index } ?: placeId,
        intent,
        mutableFlag or PendingIntent.FLAG_UPDATE_CURRENT
    )
}
