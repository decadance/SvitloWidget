package app.svitlograf.ui.main

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Release
import app.svitlograf.model.WidgetSizeClass
import kotlinx.coroutines.flow.Flow

/** What [MainViewModel] needs from the platform: system state, background work and app updates. */
interface MainPlatform {
    /** "1.2.1" */
    val appVersion: String

    /** The language picked in the app by tag: "uk", "en", or "" for the system one. */
    val languageTag: String

    val notificationsAllowed: Boolean

    val canScheduleExactAlarms: Boolean

    val ignoresBatteryOptimizations: Boolean

    val updatesEnabled: Boolean

    /** Widgets can have Material 3 looks (Android 12+). */
    val widgetLooks: Boolean

    /** The size classes the look picker offers, in picker order; Android has all of them. */
    val lookSizes: List<WidgetSizeClass> get() = WidgetSizeClass.entries

    /** The live countdown notification exists on this platform. */
    val liveCountdownSupported: Boolean

    /** Debug builds: the live countdown's debug card is shown. */
    val debugTools: Boolean

    /**
     * Whether the status bar chip for the live countdown is allowed; null where it doesn't
     * exist.
     */
    val canPromoteLive: Boolean?

    /** Whether a sync is running now. */
    val syncing: Flow<Boolean>

    fun selectLanguage(language: AppLanguage)

    fun syncNow()

    fun updateWidgets()

    fun rescheduleAlarms()

    /** Posts, updates or removes the live countdown notifications, and reschedules their ticks. */
    fun refreshLive()

    // App updates: blocking network and disk calls, which the ViewModel runs on Dispatchers.IO

    fun availableUpdate(): Release?

    fun updateCheckDue(): Boolean

    fun checkForUpdate(): Release?

    fun canInstallUpdates(): Boolean

    /** Downloads and verifies [release]; returns the APK's path. */
    fun downloadUpdate(release: Release, onProgress: (Float) -> Unit): String
}
