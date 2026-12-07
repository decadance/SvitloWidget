import ActivityKit
import SvitlografUi
import os

/// Keeps the Live Activities in step with the live countdowns the shared planner wants. It runs
/// when the app has time: on a sync, on resume, on a change of the settings and from the
/// activity's own intents. There is no push, so an activity only changes then, besides turning
/// into the outage view at its start by itself.
@MainActor
enum LiveActivities {
    private static let log = Logger(subsystem: "app.svitlograf", category: "live")
    private static let startedKey = "live_started"

    /// Runs one at a time, so overlapping triggers never request an activity twice.
    private static var last: Task<Void, Never>?

    static func refresh() async {
        let previous = last
        let task = Task { @MainActor in
            await previous?.value
            await reconcile()
        }

        last = task
        await task.value
    }

    private static func reconcile() async {
        let l10n = L10n(languageTag: AppGroup.shared.languageTag)
        let enabled = ActivityAuthorizationInfo().areActivitiesEnabled
        let wanted = enabled ? wantedCountdowns(l10n: l10n) : []
        let plan = LiveCountdownPlan(running: running(), wanted: wanted, started: storedStarted())

        for id in plan.toEnd {
            await activity(id)?.end(nil, dismissalPolicy: .immediate)
        }

        for update in plan.toUpdate {
            await activity(update.id)?.update(content(update.state))
        }

        var failed: Set<String> = []

        for want in plan.toStart where !start(want) {
            failed.insert(want.scheduleKey)
        }

        store(started: plan.started.filter { !failed.contains($0.key) })
        record()
    }

    private static var debug: Bool {
        #if DEBUG
        true
        #else
        false
        #endif
    }

    private static func wantedCountdowns(l10n: L10n) -> [LiveCountdownPlan.Wanted] {
        AppleLive.shared.countdowns(nowMs: Date.now.milliseconds, debug: debug).map { countdown in
            LiveCountdownPlan.Wanted(
                scheduleKey: countdown.scheduleKey,
                placeId: Int(countdown.placeId),
                state: LiveCountdownPlan.State(countdown, l10n: l10n)
            )
        }
    }

    private static func running() -> [LiveCountdownPlan.Running] {
        shown().map { activity in
            LiveCountdownPlan.Running(
                id: activity.id,
                scheduleKey: activity.attributes.scheduleKey,
                state: activity.content.state
            )
        }
    }

    /// The activities that are on screen, not ended or dismissed.
    private static func shown() -> [Activity<LiveCountdownAttributes>] {
        Activity<LiveCountdownAttributes>.activities.filter {
            $0.activityState == .active || $0.activityState == .stale
        }
    }

    private static func activity(_ id: String) -> Activity<LiveCountdownAttributes>? {
        Activity<LiveCountdownAttributes>.activities.first { $0.id == id }
    }

    private static func content(
        _ state: LiveCountdownAttributes.ContentState
    ) -> ActivityContent<LiveCountdownAttributes.ContentState> {
        ActivityContent(state: state, staleDate: state.staleDate)
    }

    /// Whether the activity started. Starting fails in the background, except in an intent.
    private static func start(_ want: LiveCountdownPlan.Wanted) -> Bool {
        do {
            _ = try Activity.request(
                attributes: LiveCountdownAttributes(
                    scheduleKey: want.scheduleKey,
                    placeId: want.placeId
                ),
                content: content(want.state),
                pushType: nil
            )

            return true
        } catch {
            log.error("cannot start \(want.scheduleKey): \(error.localizedDescription)")

            return false
        }
    }

    /// The debug card's "shown" line.
    private static func record() {
        let placeIds = shown().map { KotlinInt(int: Int32($0.attributes.placeId)) }

        AppleLive.shared.recordShown(placeIds: placeIds)
    }

    private static func storedStarted() -> [String: Int64] {
        let stored = UserDefaults.standard.dictionary(forKey: startedKey) ?? [:]

        return stored.compactMapValues { ($0 as? NSNumber)?.int64Value }
    }

    private static func store(started: [String: Int64]) {
        UserDefaults.standard.set(started, forKey: startedKey)
    }
}

extension LiveCountdownAttributes.ContentState {
    init(_ countdown: LiveCountdownState, l10n: L10n) {
        self.init(
            before: countdown.before,
            startMs: countdown.startMs,
            endMs: countdown.endMs,
            trackStartMs: countdown.trackStartMs,
            startTime: countdown.startTime,
            endTime: countdown.endTime,
            label: l10n.scheduleLabel(countdown.label),
            languageTag: l10n.language
        )
    }
}
