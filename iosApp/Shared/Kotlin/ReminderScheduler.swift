#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif
import os
import UserNotifications

/// Schedules the "power goes off soon" notifications ahead of time, as iOS has no alarms.
struct ReminderScheduler {
    private static let idPrefix = "remind_"
    private static let lateDelay: TimeInterval = 2
    private static let log = Logger(subsystem: "app.svitlograf", category: "reminders")

    /// Replaces the pending reminders with the soonest ones the stored schedule plans.
    func reschedule(l10n: L10n) async {
        let center = UNUserNotificationCenter.current()
        let pending = await center.pendingNotificationRequests()

        center.removePendingNotificationRequests(
            withIdentifiers: pending.map(\.identifier).filter { $0.hasPrefix(Self.idPrefix) }
        )

        let planned = AppleSync.shared.plannedReminders(limit: SyncCoordinator.reminderLimit)

        for request in requests(for: planned, l10n: l10n) {
            do {
                try await center.add(request)
            } catch {
                Self.log.error("cannot add \(request.identifier): \(error.localizedDescription)")
            }
        }

        #if DEBUG
        let count = await center.pendingNotificationRequests().count
        Self.log.info("pending reminders: \(count) of \(planned.count) planned")
        #endif
    }

    /// One notification request per planned reminder; the pure part, for tests.
    func requests(for reminders: [PlannedReminder], l10n: L10n) -> [UNNotificationRequest] {
        reminders.map { reminder in
            let content = UNMutableNotificationContent()

            content.title = reminder.minutesLeft <= 1
                ? l10n.text("remind_now")
                : l10n.text("remind_title", Int(reminder.minutesLeft))
            content.body = l10n.text(
                "remind_body",
                l10n.scheduleLabel(reminder.label),
                reminder.start,
                reminder.end
            )
            content.sound = .default
            content.userInfo = ["place": Int(reminder.placeId)]

            return UNNotificationRequest(
                identifier: reminder.id,
                content: content,
                trigger: trigger(at: reminder.fireAtMs)
            )
        }
    }

    private func trigger(at fireAtMs: Int64) -> UNCalendarNotificationTrigger {
        let fireDate = Date(timeIntervalSince1970: Double(fireAtMs) / 1000)
        let date = max(fireDate, Date(timeIntervalSinceNow: Self.lateDelay))
        let components = Calendar.current.dateComponents(
            [.year, .month, .day, .hour, .minute, .second],
            from: date
        )

        return UNCalendarNotificationTrigger(dateMatching: components, repeats: false)
    }
}
