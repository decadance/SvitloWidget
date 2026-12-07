package app.svitlograf.apple

import app.svitlograf.schedule.ScheduleCalculator
import app.svitlograf.ui.main.AppShortcutPlan

/** What the Home Screen quick actions show, from the App Group storage. */
object AppleShortcuts {
    /** The addresses of the shortcut menu at [nowMs], with their state. */
    fun addresses(nowMs: Long): List<AppShortcutPlan.Address> =
        AppShortcutPlan.addresses(
            places = AppGroup.prefs.places,
            feed = AppGroup.feedStorage.load(),
            now = ScheduleCalculator.fromEpochMillis(nowMs),
        )
}
