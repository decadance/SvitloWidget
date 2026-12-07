import Foundation
import SvitlografUi
import Testing
import UserNotifications

@testable import Svitlograf

struct ReminderRequestsTests {
    private let l10n = L10n(languageTag: "en")
    private let scheduler = ReminderScheduler()

    private func request(minutesLeft: Int32 = 15, fireAt: Date) -> UNNotificationRequest {
        scheduler.requests(for: [reminder(minutesLeft: minutesLeft, fireAt: fireAt)], l10n: l10n)[0]
    }

    private func reminder(minutesLeft: Int32, fireAt: Date) -> PlannedReminder {
        PlannedReminder(
            id: "remind_odeska-oblast_2.1_1000",
            fireAtMs: Int64(fireAt.timeIntervalSince1970 * 1000),
            minutesLeft: minutesLeft,
            start: "14:00",
            end: "18:00",
            label: ScheduleLabel(group: "2.1", places: [], manyPlaces: false),
            placeId: 3
        )
    }

    @Test func requestKeepsTheReminderIdAndPlace() {
        let fireAt = Date(timeIntervalSinceNow: 3600)
        let request = request(fireAt: fireAt)

        #expect(request.identifier == "remind_odeska-oblast_2.1_1000")
        #expect(request.content.userInfo["place"] as? Int == 3)
    }

    @Test func triggerMatchesTheFireTimeToTheSecond() {
        let fireAt = Date(timeIntervalSinceNow: 7200)
        let request = request(fireAt: fireAt)
        let trigger = request.trigger as? UNCalendarNotificationTrigger
        let expected = Calendar.current.dateComponents(
            [.year, .month, .day, .hour, .minute, .second],
            from: fireAt
        )

        #expect(trigger?.dateComponents == expected)
        #expect(trigger?.repeats == false)
    }

    @Test func titleCountsMinutesOrSaysNow() {
        let fireAt = Date(timeIntervalSinceNow: 3600)
        let soon = request(minutesLeft: 15, fireAt: fireAt)
        let now = request(minutesLeft: 1, fireAt: fireAt)

        #expect(soon.content.title == "Power goes off in 15 min")
        #expect(now.content.title == "Power is going off now")
    }

    @Test func bodyNamesTheGroupAndTheOutage() {
        let fireAt = Date(timeIntervalSinceNow: 3600)
        let request = request(fireAt: fireAt)

        #expect(request.content.body == "Group 2.1: 14:00–18:00. Charge what you need.")
    }

    @Test func ukrainianTitleUsesTheUkrainianTexts() {
        let fireAt = Date(timeIntervalSinceNow: 3600)
        let request = scheduler.requests(
            for: [reminder(minutesLeft: 15, fireAt: fireAt)],
            l10n: L10n(languageTag: "uk")
        )[0]

        #expect(request.content.title.contains("15"))
        #expect(request.content.title != "Power goes off in 15 min")
    }
}
