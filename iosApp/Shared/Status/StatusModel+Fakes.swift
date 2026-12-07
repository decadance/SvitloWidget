import Foundation

// Fakes for previews and tests: Odesa, group 2.1, the Android widget gallery's schedule.
// The moment is "now", so countdown timers in previews run.

extension L10n {
    static let previewEnglish = L10n(languageTag: "en")
    static let previewUkrainian = L10n(languageTag: "uk")
}

extension Array where Element == Bool {
    /// 03:30–10:30 and 14:00–18:00 off.
    static let previewToday = slots(off: [(3.5, 10.5), (14, 18)])

    /// 06:00–10:00 and 13:30–20:30 off.
    static let previewTomorrow = slots(off: [(6, 10), (13.5, 20.5)])

    private static func slots(off ranges: [(from: Double, to: Double)]) -> [Bool] {
        (0..<48).map { slot in
            let hour = Double(slot) / 2

            return ranges.contains { hour >= $0.from && hour < $0.to }
        }
    }
}

extension UpcomingRowText {
    static let previewOutage = UpcomingRowText(
        day: "Today",
        time: "14:00–18:00",
        duration: "4 h",
        isOutage: true
    )

    static let previewNote = UpcomingRowText(
        day: "Tomorrow",
        time: "no schedule yet",
        duration: "",
        isOutage: false
    )
}

extension StatusModel {
    static let maxUpcoming = 9

    /// Power on at 13:10, off at 14:00.
    static var previewOn: StatusModel {
        preview(
            power: .on,
            nextSwitch: .init(offAt: "14:00", inMinutes: 50),
            nowMinute: 13 * 60 + 10,
            upcoming: [
                .init(label: .today, time: "14:00–18:00", note: nil, durationMinutes: 240),
                .init(label: .tomorrow, time: "06:00–10:00", note: nil, durationMinutes: 240),
                .init(label: .tomorrow, time: "13:30–20:30", note: nil, durationMinutes: 420)
            ]
        )
    }

    /// The gallery's sample for a widget that isn't set up: [previewOn] in the app's language.
    static func demo(languageTag: String) -> StatusModel {
        let model = previewOn

        return StatusModel(
            atMs: model.atMs,
            placeId: model.placeId,
            title: model.title,
            updated: model.updated,
            configured: model.configured,
            power: model.power,
            nextSwitch: model.nextSwitch,
            idle: model.idle,
            emergency: model.emergency,
            fact: model.fact,
            days: model.days,
            timeline: model.timeline,
            nowMinute: model.nowMinute,
            upcoming: model.upcoming,
            languageTag: languageTag
        )
    }

    /// Power off since 14:00, back at 18:00; the channel says it is on.
    static var previewOffMismatch: StatusModel {
        preview(
            power: .off,
            nextSwitch: .init(backAt: "18:00", inMinutes: 214, sinceMinutesAgo: 26),
            nowMinute: 14 * 60 + 26,
            fact: .init(known: true, on: true, elapsedMinutes: 135, mismatch: true),
            manyPlaces: true,
            upcoming: [
                .init(label: .now, time: "14:00–18:00", note: nil, durationMinutes: 240),
                .init(label: .tomorrow, time: "06:00–10:00", note: nil, durationMinutes: 240),
                .init(label: .tomorrow, time: "13:30–20:30", note: nil, durationMinutes: 420)
            ]
        )
    }

    static var previewEmergency: StatusModel {
        preview(
            power: .on,
            nextSwitch: .init(offAt: "14:00", inMinutes: 50),
            nowMinute: 13 * 60 + 10,
            emergency: true
        )
    }

    /// Power on, the next outage tomorrow at 06:00.
    static var previewOffTomorrow: StatusModel {
        preview(
            power: .on,
            nextSwitch: .init(offTomorrowAt: "06:00", inMinutes: 17 * 60),
            nowMinute: 13 * 60,
            tomorrow: true
        )
    }

    /// The last fetch is older than an hour.
    static var previewStale: StatusModel {
        preview(
            power: .on,
            nextSwitch: .init(offAt: "14:00", inMinutes: 50),
            nowMinute: 13 * 60 + 10,
            updated: Updated(time: "11:52", stale: true)
        )
    }

    /// Today's last outage is over and tomorrow's schedule isn't out.
    static var previewNoMoreToday: StatusModel {
        preview(
            power: .on,
            nextSwitch: nil,
            idle: .untilEndOfDay,
            nowMinute: 19 * 60 + 5,
            tomorrow: false,
            upcoming: [
                .init(label: .today, time: nil, note: .noMore, durationMinutes: nil),
                .init(label: .tomorrow, time: nil, note: .noScheduleYet, durationMinutes: nil)
            ]
        )
    }

    /// No region or group yet.
    static var previewUnconfigured: StatusModel {
        StatusModel(
            atMs: Date.now.milliseconds,
            placeId: 1,
            title: Title(placeName: "", group: nil, manyPlaces: false),
            updated: nil,
            configured: false,
            power: .unknown,
            nextSwitch: nil,
            idle: .setup,
            emergency: false,
            fact: nil,
            days: [],
            timeline: [],
            nowMinute: 0,
            upcoming: [],
            languageTag: "en"
        )
    }

    private static func preview(
        power: PowerState,
        nextSwitch: NextSwitch?,
        idle: Idle? = nil,
        nowMinute: Int,
        updated: Updated? = Updated(time: "13:09", stale: false),
        emergency: Bool = false,
        fact: Fact? = nil,
        manyPlaces: Bool = false,
        tomorrow: Bool = true,
        upcoming: [UpcomingItem] = []
    ) -> StatusModel {
        StatusModel(
            atMs: Date.now.milliseconds,
            placeId: 1,
            title: Title(placeName: "Odesa", group: "2.1", manyPlaces: manyPlaces),
            updated: updated,
            configured: true,
            power: power,
            nextSwitch: nextSwitch,
            idle: idle,
            emergency: emergency,
            fact: fact,
            days: dayLines(tomorrow: tomorrow),
            timeline: timelineDays(tomorrow: tomorrow),
            nowMinute: nowMinute,
            upcoming: upcoming,
            languageTag: "en"
        )
    }

    private static func dayLines(tomorrow: Bool) -> [DayLine] {
        let today = DayLine(day: .today, outages: "03:30–10:30, 14:00–18:00", powerMinutes: 780)
        let next = DayLine(
            day: .tomorrow,
            outages: "06:00–10:00, 13:30–20:30",
            powerMinutes: 780
        )

        return tomorrow ? [today, next] : [today]
    }

    private static func timelineDays(tomorrow: Bool) -> [TimelineDay] {
        let today = TimelineDay(day: .today, off: .previewToday)
        let next = TimelineDay(day: .tomorrow, off: .previewTomorrow)

        return tomorrow ? [today, next] : [today]
    }
}

private extension StatusModel.NextSwitch {
    init(offAt time: String, inMinutes: Int) {
        self.init(
            atMs: Date.now.milliseconds + Int64(inMinutes) * 60_000,
            sinceMs: Date.now.milliseconds - 3 * 3_600_000,
            time: time,
            tomorrow: false,
            powerReturns: false
        )
    }

    init(offTomorrowAt time: String, inMinutes: Int) {
        self.init(
            atMs: Date.now.milliseconds + Int64(inMinutes) * 60_000,
            sinceMs: Date.now.milliseconds - 3 * 3_600_000,
            time: time,
            tomorrow: true,
            powerReturns: false
        )
    }

    init(backAt time: String, inMinutes: Int, sinceMinutesAgo: Int) {
        self.init(
            atMs: Date.now.milliseconds + Int64(inMinutes) * 60_000,
            sinceMs: Date.now.milliseconds - Int64(sinceMinutesAgo) * 60_000,
            time: time,
            tomorrow: false,
            powerReturns: true
        )
    }
}
