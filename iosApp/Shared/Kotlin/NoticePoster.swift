#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif
import UserNotifications

/// What a notice says, before it becomes a notification.
struct NoticeContent: Equatable {
    let identifier: String
    let title: String
    let body: String
    let placeId: Int?
}

/// Posts the notices a fresh feed brought: changed schedules and emergency outages.
struct NoticePoster {
    func post(_ announcements: [Announcement], l10n: L10n) async {
        let center = UNUserNotificationCenter.current()
        let settings = await center.notificationSettings()

        guard settings.authorizationStatus == .authorized
            || settings.authorizationStatus == .provisional else { return }

        for announcement in announcements {
            guard let notice = content(for: announcement, l10n: l10n) else { continue }

            try? await center.add(request(for: notice))
        }
    }

    /// The words of one announcement; the pure part, for tests.
    func content(for announcement: Announcement, l10n: L10n) -> NoticeContent? {
        switch announcement {
        case let changed as AnnouncementScheduleChanged:
            return scheduleContent(changed, l10n: l10n)
        case let emergency as AnnouncementEmergency:
            return emergencyContent(emergency, l10n: l10n)
        default:
            return nil
        }
    }

    private func request(for notice: NoticeContent) -> UNNotificationRequest {
        let content = UNMutableNotificationContent()

        content.title = notice.title
        content.body = notice.body
        content.sound = .default

        if let placeId = notice.placeId { content.userInfo = ["place": placeId] }

        return UNNotificationRequest(identifier: notice.identifier, content: content, trigger: nil)
    }

    private func scheduleContent(
        _ announcement: AnnouncementScheduleChanged,
        l10n: L10n
    ) -> NoticeContent {
        let label = l10n.scheduleLabel(announcement.label)
        let titleKey = announcement.onlyNewDays ? "notif_new_title" : "notif_changed_title"
        let lines = AppleSync.shared.days(announcement: announcement).map { day in
            l10n.text(
                day.changed ? "notif_day_changed" : "notif_day_new",
                dayLabel(day, l10n: l10n),
                day.outages ?? l10n.text("no_outages")
            )
        }

        return NoticeContent(
            identifier: "changes_\(announcement.placeId)",
            title: l10n.text(titleKey, label),
            body: lines.joined(separator: "\n"),
            placeId: Int(announcement.placeId)
        )
    }

    private func emergencyContent(
        _ announcement: AnnouncementEmergency,
        l10n: L10n
    ) -> NoticeContent {
        let name = announcement.region.name(language: l10n.language)

        return NoticeContent(
            identifier: "emergency_\(announcement.region.id)",
            title: l10n.text(announcement.on ? "notif_emergency_on" : "notif_emergency_off"),
            body: l10n.text(
                announcement.on ? "notif_emergency_on_body" : "notif_emergency_off_body",
                name
            ),
            placeId: nil
        )
    }

    private func dayLabel(_ day: AnnouncedDay, l10n: L10n) -> String {
        let formatted = l10n.dayMonth(
            year: Int(day.year),
            month: Int(day.month),
            day: Int(day.dayOfMonth)
        )

        switch day.relative {
        case RelativeDay.today: return l10n.text("day_today")
        case RelativeDay.tomorrow: return l10n.text("day_tomorrow", formatted)
        default: return formatted
        }
    }
}
