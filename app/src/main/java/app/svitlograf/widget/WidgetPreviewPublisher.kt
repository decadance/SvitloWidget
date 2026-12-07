package app.svitlograf.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.BroadcastReceiver
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.glance.appwidget.GlanceAppWidgetManager
import app.svitlograf.BuildConfig
import app.svitlograf.Widget
import app.svitlograf.localization.language
import app.svitlograf.localization.withLanguage
import app.svitlograf.model.PowerSnapshot
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.storage.PreferenceStorage
import app.svitlograf.storage.PublishedPreview
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the widget picker's generated previews (Android 15+) current, for the base widget and each
 * preset: Glance renders [SvitlografWidget.providePreview], the selected address's schedule (the
 * demo when nothing is set up) with the launcher's colours.
 *
 * The system takes about two publications an hour for each provider, so a preview is published
 * only when there is none, or when what it shows changed: at once for a new app build, else at
 * most every [MIN_GAP_MS]. A rate-limited attempt is retried on the next trigger. Below Android 15
 * the picker shows the provider's previewLayout or previewImage.
 */
object WidgetPreviewPublisher {
    /** The least time between two publications for one provider, unless the app was updated. */
    const val MIN_GAP_MS = 20 * 60_000L

    /**
     * Publishes the previews in the background when they're missing or out of date. A receiver
     * passes its [pending] result (`goAsync()`), finished when done; null when it has none.
     */
    fun refresh(ctx: Context, pending: BroadcastReceiver.PendingResult? = null) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            pending?.finish()
            return
        }

        val appCtx = ctx.applicationContext
        scope.launch {
            try {
                mutex.withLock { refreshNow(appCtx) }
            } finally {
                pending?.finish()
            }
        }
    }

    /**
     * What the previews show and are made for: the app build, the address, the language, its power
     * state and days, and the chosen looks. Starts with the build, which [isDue] compares alone.
     */
    fun signature(ctx: Context, data: WidgetData, prefs: PreferenceStorage): String {
        val place = data.place?.takeUnless { data.demo }
        val snapshot = PowerSnapshot.build(data.region, data.place?.group, data.now)
        val language = ctx.withLanguage(data.language).language()
        val looks = WidgetSizeClass.entries.joinToString(",") {
            prefs.widgets.appLook(it).toString()
        }

        return listOf(
            build(ctx),
            if (data.demo) "demo" else place?.id,
            place?.name,
            data.place?.group,
            language,
            snapshot.power,
            snapshot.today?.signature ?: "-",
            snapshot.tomorrow?.signature ?: "-",
            looks,
        ).joinToString("|")
    }

    /**
     * The provider's preview needs publishing: the launcher has none, nothing was published yet,
     * or what it shows changed (for a new build at once, else after [MIN_GAP_MS]).
     */
    fun isDue(
        published: PublishedPreview?,
        signature: String,
        nowMs: Long,
        hasPreviews: Boolean,
    ): Boolean {
        if (!hasPreviews || published == null) return true
        if (published.signature == signature) return false

        val newBuild = published.signature.substringBefore(SEPARATOR) !=
            signature.substringBefore(SEPARATOR)

        return newBuild || nowMs - published.atMs >= MIN_GAP_MS
    }

    private const val TAG = "WidgetPreviewPublisher"
    private const val SEPARATOR = '|'

    // Outlives the screen or receiver that starts a refresh, so leaving it doesn't cancel it.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    // One publication at a time: a second trigger then sees the first one's stored signature.
    private val mutex = Mutex()

    /** An update clears the previews, so a new build (version or install time) publishes anew. */
    private fun build(ctx: Context): String {
        val installedAt = runCatching { lastUpdateTime(ctx) }.getOrDefault(0L)

        return "${BuildConfig.VERSION_CODE}.$installedAt"
    }

    private fun lastUpdateTime(ctx: Context): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ctx.packageManager
                .getPackageInfo(ctx.packageName, PackageManager.PackageInfoFlags.of(0))
                .lastUpdateTime
        } else {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).lastUpdateTime
        }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun refreshNow(ctx: Context) {
        val prefs = PreferenceStorage(ctx)
        val signature = signature(ctx, WidgetData.forPicker(ctx, preset = null), prefs)
        val installed = AppWidgetManager
            .getInstance(ctx)
            .getInstalledProvidersForPackage(ctx.packageName, null)

        (listOf<WidgetPreset?>(null) + WidgetPreset.entries).forEach { preset ->
            val receiver = preset?.receiver ?: Widget::class.java
            // Missing when the provider isn't installed (e.g. in unit tests): nothing to publish.
            val info = installed.firstOrNull { it.provider.className == receiver.name }
            if (info != null) publish(ctx, prefs, preset, info, signature)
        }
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun publish(
        ctx: Context,
        prefs: PreferenceStorage,
        preset: WidgetPreset?,
        info: AppWidgetProviderInfo,
        signature: String,
    ) {
        val providerKey = preset?.providerKey.orEmpty()
        val nowMs = System.currentTimeMillis()
        val due = isDue(
            published = prefs.widgets.publishedPreview(providerKey),
            signature = signature,
            nowMs = nowMs,
            hasPreviews = info.generatedPreviewCategories != 0,
        )
        if (!due) return

        val receiver = preset?.receiver ?: Widget::class.java
        val result = GlanceAppWidgetManager(ctx).setWidgetPreviews(receiver.kotlin)

        if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
            prefs.widgets.setPublishedPreview(providerKey, PublishedPreview(signature, nowMs))
        } else {
            Log.i(TAG, "Widget previews of $receiver rate-limited; retrying on the next trigger")
        }
    }
}
