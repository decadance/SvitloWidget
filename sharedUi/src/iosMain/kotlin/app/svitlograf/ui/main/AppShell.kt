package app.svitlograf.ui.main

import androidx.compose.runtime.staticCompositionLocalOf
import app.svitlograf.apple.AppleWidgetFamily

/** What only the Swift app can do: notifications, widgets, sync, and native screens. */
interface AppShell {
    val notificationsAllowed: Boolean

    /** A debug build of the Swift app: the live countdown's debug card is shown. */
    val debugTools: Boolean

    /** Live Activities are switched on for the app in the system settings. */
    val liveActivitiesAllowed: Boolean

    fun requestNotifications(onResult: () -> Unit)

    fun openNotificationSettings()

    fun openAppSettings()

    fun syncNow()

    fun reloadWidgets()

    fun rescheduleReminders()

    /** Starts, updates or ends the Live Activities. */
    fun refreshLive()

    fun languageChanged()

    fun openMap()

    fun openPrivacy()

    /** Says how to add a widget of [family]; null: any widget. */
    fun showAddWidgetHelp(family: AppleWidgetFamily?)

    fun showBadChannelLink()
}

val LocalAppShell = staticCompositionLocalOf<AppShell> {
    error("MainViewController provides the shell")
}
