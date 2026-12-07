package app.svitlograf.ui.system

/** A permission the app may lack. */
enum class AppPermission {
    NOTIFICATIONS,

    /** Reminders need exact alarms to fire on time. */
    EXACT_ALARMS,
    BATTERY_EXEMPTION,
}
