import Foundation

/// What the status views show at one moment: `StatusState` from `:shared`, as plain Swift values.
struct StatusModel: Equatable, Hashable {
    enum PowerState { case on, off, unknown }

    enum Idle { case setup, notPublished, tapRefresh, noMoreToday, untilEndOfDay, noChange }

    enum Day { case today, tomorrow }

    enum UpcomingLabel { case now, today, tomorrow }

    enum UpcomingNote { case noMore, noScheduleYet, noOutages }

    struct Title: Equatable, Hashable {
        let placeName: String
        let group: String?
        let manyPlaces: Bool
    }

    struct Updated: Equatable, Hashable {
        let time: String
        let stale: Bool
    }

    struct NextSwitch: Equatable, Hashable {
        let atMs: Int64
        /// When the current state began; midnight of today when the schedule doesn't say.
        let sinceMs: Int64
        let time: String
        let tomorrow: Bool
        let powerReturns: Bool

        var date: Date { Date(milliseconds: atMs) }
        var since: Date { Date(milliseconds: sinceMs) }
    }

    struct Fact: Equatable, Hashable {
        let known: Bool
        let on: Bool
        let elapsedMinutes: Int
        let mismatch: Bool
    }

    struct DayLine: Equatable, Hashable {
        let day: Day
        let outages: String?
        let powerMinutes: Int?
    }

    struct TimelineDay: Equatable, Hashable {
        let day: Day
        let off: [Bool]
    }

    struct UpcomingItem: Equatable, Hashable {
        let label: UpcomingLabel
        let time: String?
        let note: UpcomingNote?
        let durationMinutes: Int?
    }

    let atMs: Int64
    let placeId: Int
    let title: Title
    let updated: Updated?
    let configured: Bool
    let power: PowerState
    let nextSwitch: NextSwitch?
    let idle: Idle?
    let emergency: Bool
    let fact: Fact?
    let days: [DayLine]
    let timeline: [TimelineDay]
    let nowMinute: Int
    let upcoming: [UpcomingItem]
    let languageTag: String

    var date: Date { Date(milliseconds: atMs) }
}

extension Date {
    init(milliseconds: Int64) {
        self.init(timeIntervalSince1970: TimeInterval(milliseconds) / 1000)
    }

    var milliseconds: Int64 {
        Int64((timeIntervalSince1970 * 1000).rounded())
    }
}
