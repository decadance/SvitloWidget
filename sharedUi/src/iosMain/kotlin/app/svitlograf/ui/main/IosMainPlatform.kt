package app.svitlograf.ui.main

import app.svitlograf.apple.AppGroup
import app.svitlograf.apple.AppleWidgetFamily
import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.Release
import app.svitlograf.model.WidgetSizeClass
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import platform.Foundation.NSBundle

/** [MainPlatform] on iOS: system state and background work go through the Swift [AppShell]. */
internal class IosMainPlatform(private val shell: AppShell) : MainPlatform {
    override val appVersion: String
        get() = NSBundle.mainBundle
            .objectForInfoDictionaryKey("CFBundleShortVersionString") as? String
            ?: ""

    override val languageTag: String
        get() = AppGroup.prefs.language

    override val notificationsAllowed: Boolean
        get() = shell.notificationsAllowed

    override val canScheduleExactAlarms: Boolean = true

    override val ignoresBatteryOptimizations: Boolean = true

    override val updatesEnabled: Boolean = false

    override val widgetLooks: Boolean = true

    override val lookSizes: List<WidgetSizeClass> = AppleWidgetFamily.entries.map { it.sizeClass }

    override val liveCountdownSupported: Boolean = true

    override val debugTools: Boolean
        get() = shell.debugTools

    override val canPromoteLive: Boolean?
        get() = shell.liveActivitiesAllowed

    override val syncing: Flow<Boolean> = flowOf(false)

    override fun selectLanguage(language: AppLanguage) {
        AppGroup.prefs.language = language.tag
        AppLocale.select(language)
        shell.languageChanged()
    }

    override fun syncNow() = shell.syncNow()

    override fun updateWidgets() = shell.reloadWidgets()

    override fun rescheduleAlarms() = shell.rescheduleReminders()

    override fun refreshLive() = shell.refreshLive()

    override fun availableUpdate(): Release? = null

    override fun updateCheckDue(): Boolean = false

    override fun checkForUpdate(): Release? = null

    override fun canInstallUpdates(): Boolean = false

    override fun downloadUpdate(release: Release, onProgress: (Float) -> Unit): String =
        throw UnsupportedOperationException("No app updates on iOS")
}
