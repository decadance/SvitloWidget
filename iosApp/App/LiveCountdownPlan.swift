import Foundation

/// What to do to the running Live Activities so that they match the countdowns the shared
/// planner wants: pure, so it is tested without ActivityKit.
struct LiveCountdownPlan: Equatable {
    typealias State = LiveCountdownAttributes.ContentState

    struct Running: Equatable {
        let id: String
        let scheduleKey: String
        let state: State
    }

    struct Wanted: Equatable {
        let scheduleKey: String
        let placeId: Int
        let state: State
    }

    /// Activity ids to end.
    let toEnd: [String]
    /// The running activities whose content changed, with the new content.
    let toUpdate: [Running]
    let toStart: [Wanted]
    /// Schedule key → the start of the outage whose activity is on or about to start, or that
    /// the user swiped away; kept so a swiped one isn't brought back.
    let started: [String: Int64]

    /// [started] is what [started] of the last plan said.
    init(running: [Running], wanted: [Wanted], started: [String: Int64]) {
        let wantedByKey = Dictionary(wanted.map { ($0.scheduleKey, $0) }) { first, _ in first }
        var toEnd: [String] = []
        var toUpdate: [Running] = []
        var kept: Set<String> = []

        for activity in running {
            // An activity of an outage that is over, no longer wanted or doubled is ended.
            guard let want = wantedByKey[activity.scheduleKey],
                  want.state.startMs == activity.state.startMs,
                  kept.insert(activity.scheduleKey).inserted
            else {
                toEnd.append(activity.id)
                continue
            }

            if want.state != activity.state {
                toUpdate.append(Running(id: activity.id, scheduleKey: want.scheduleKey, state: want.state))
            }
        }

        var toStart: [Wanted] = []
        var nextStarted: [String: Int64] = [:]

        for want in wantedByKey.values.sorted(by: { $0.scheduleKey < $1.scheduleKey }) {
            nextStarted[want.scheduleKey] = want.state.startMs

            if kept.contains(want.scheduleKey) { continue }
            if started[want.scheduleKey] == want.state.startMs { continue }

            toStart.append(want)
        }

        self.toEnd = toEnd
        self.toUpdate = toUpdate
        self.toStart = toStart
        self.started = nextStarted
    }
}
