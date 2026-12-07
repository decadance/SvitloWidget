#if SVITLOGRAF_UI
import BackgroundTasks
import SvitlografUi
#else
import SvitlografCore
#endif
import os
import WidgetKit

/// Runs the sync and keeps notifications and widgets in step with it.
@MainActor
final class SyncCoordinator {
    nonisolated static let taskId = "app.svitlograf.sync"
    nonisolated static let reminderLimit: Int32 = 64

    private static let refreshInterval: TimeInterval = 15 * 60
    private static let log = Logger(subsystem: "app.svitlograf", category: "sync")

    private let poster = NoticePoster()
    private let scheduler = ReminderScheduler()

    /// The single place that reloads widgets: Kotlin never calls WidgetKit.
    static func reloadWidgets() {
        WidgetCenter.shared.reloadAllTimelines()

        #if SVITLOGRAF_UI
        QuickActions.update()
        #endif
    }

    /// Asks the system for a background refresh; unavailable in extensions.
    static func scheduleBackgroundRefresh() {
        #if SVITLOGRAF_UI
        let request = BGAppRefreshTaskRequest(identifier: taskId)

        request.earliestBeginDate = Date(timeIntervalSinceNow: refreshInterval)

        do {
            try BGTaskScheduler.shared.submit(request)
        } catch {
            log.error("Cannot schedule the background refresh: \(error.localizedDescription)")
        }
        #endif
    }

    /// Fetches the feed and the channels, tells the user what changed, and refreshes the rest.
    func sync() async {
        do {
            let outcome = try await AppleSync.shared.run()

            await poster.post(outcome.announcements, l10n: currentL10n)
            Self.log.info("sync done, succeeded: \(outcome.succeeded)")
        } catch {
            Self.log.error("sync failed: \(error.localizedDescription)")
        }

        await rescheduleReminders()
        Self.reloadWidgets()
    }

    func rescheduleReminders() async {
        await scheduler.reschedule(l10n: currentL10n)

        #if SVITLOGRAF_UI
        await LiveActivities.refresh()
        #endif
    }

    /// The texts of the in-app language, read when a notification is built.
    private var currentL10n: L10n {
        L10n(languageTag: AppGroup.shared.languageTag)
    }
}
