package app.svitlograf.ui.main

import app.svitlograf.localization.AppLanguage
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.component.LiveDebugAction
import app.svitlograf.ui.component.PlaceEditorActions
import app.svitlograf.ui.system.AppPermission

/**
 * Everything the main screen can do, the addresses and the selected one's settings included;
 * every member is a no-op by default, so previews override none.
 */
interface MainActions : PlaceEditorActions {
    // Settings
    fun setReminderMinutes(minutes: Int) {}
    fun setLanguage(language: AppLanguage) {}
    /** Opens the system screen that grants [permission]. */
    fun allow(permission: AppPermission) {}

    // Live countdown
    fun setLiveCountdown(enabled: Boolean) {}
    /** Debug builds: starts or clears a fake outage. */
    fun runLiveDebug(action: LiveDebugAction) {}

    // Widget looks
    fun setLook(size: WidgetSizeClass, index: Int) {}
    /** Adds a widget of [size] in the look chosen for it to the home screen. */
    fun addLook(size: WidgetSizeClass) {}

    // Sync and app updates
    fun refreshNow() {}
    fun checkUpdates() {}
    fun startUpdate() {}
    fun openPrivacy() {}
}
