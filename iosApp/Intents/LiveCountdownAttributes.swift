import ActivityKit
import Foundation

/// The Live Activity of one followed schedule's live countdown: counting down to an outage, then
/// to the power coming back.
struct LiveCountdownAttributes: ActivityAttributes {
    /// The schedule's key: one activity per schedule.
    let scheduleKey: String
    /// The address a tap opens.
    let placeId: Int

    struct ContentState: Codable, Hashable {
        /// The outage hasn't started: counting down to it, else to its end.
        let before: Bool
        /// The outage, epoch ms.
        let startMs: Int64
        let endMs: Int64
        /// Where the progress track begins: the start of the reminder lead time, epoch ms.
        let trackStartMs: Int64
        /// The outage's times as the notifications write them: "14:00", "24:00" at midnight.
        let startTime: String
        let endTime: String
        /// "Group 2.1", or "Home, Work · group 2.1", in the app language.
        let label: String
        let languageTag: String

        var start: Date { Date(milliseconds: startMs) }
        var end: Date { Date(milliseconds: endMs) }
        var trackStart: Date { Date(milliseconds: trackStartMs) }

        /// When the system marks the content stale: at the outage start before it, so the view
        /// switches to the outage without a push, and at its end during it.
        var staleDate: Date { before ? start : end }
    }
}
