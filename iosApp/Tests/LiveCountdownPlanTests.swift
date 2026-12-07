import Testing

@testable import Svitlograf

struct LiveCountdownPlanTests {
    private typealias Plan = LiveCountdownPlan

    private func state(
        before: Bool = true,
        startMs: Int64 = 1_000,
        languageTag: String = "en"
    ) -> LiveCountdownAttributes.ContentState {
        LiveCountdownAttributes.ContentState(
            before: before,
            startMs: startMs,
            endMs: startMs + 4 * 3_600_000,
            trackStartMs: startMs - 900_000,
            startTime: "14:00",
            endTime: "18:00",
            label: "Group 2.1",
            languageTag: languageTag
        )
    }

    private func wanted(
        _ state: LiveCountdownAttributes.ContentState,
        key: String = "a"
    ) -> Plan.Wanted {
        Plan.Wanted(scheduleKey: key, placeId: 1, state: state)
    }

    private func running(
        _ state: LiveCountdownAttributes.ContentState,
        id: String = "1",
        key: String = "a"
    ) -> Plan.Running {
        Plan.Running(id: id, scheduleKey: key, state: state)
    }

    @Test func startsWhenNothingRuns() {
        let plan = Plan(running: [], wanted: [wanted(state())], started: [:])

        #expect(plan.toStart.map(\.scheduleKey) == ["a"])
        #expect(plan.toEnd.isEmpty)
        #expect(plan.toUpdate.isEmpty)
        #expect(plan.started == ["a": 1_000])
    }

    @Test func doesNotRestartAnOutageTheUserSwipedAway() {
        let plan = Plan(running: [], wanted: [wanted(state())], started: ["a": 1_000])

        #expect(plan.toStart.isEmpty)
        #expect(plan.started == ["a": 1_000])
    }

    @Test func updatesWhenThePhaseChanged() {
        let plan = Plan(
            running: [running(state(before: true))],
            wanted: [wanted(state(before: false))],
            started: ["a": 1_000]
        )

        #expect(plan.toUpdate.map(\.id) == ["1"])
        #expect(plan.toUpdate.first?.state.before == false)
        #expect(plan.toStart.isEmpty)
        #expect(plan.toEnd.isEmpty)
    }

    @Test func doesNothingForAnEqualState() {
        let plan = Plan(
            running: [running(state())],
            wanted: [wanted(state())],
            started: ["a": 1_000]
        )

        #expect(plan.toUpdate.isEmpty)
        #expect(plan.toStart.isEmpty)
        #expect(plan.toEnd.isEmpty)
    }

    @Test func endsWhatIsNoLongerWanted() {
        let plan = Plan(running: [running(state())], wanted: [], started: ["a": 1_000])

        #expect(plan.toEnd == ["1"])
        #expect(plan.started.isEmpty)
    }

    @Test func endsAndStartsAgainForANewOutage() {
        let plan = Plan(
            running: [running(state(startMs: 1_000))],
            wanted: [wanted(state(startMs: 9_000_000))],
            started: ["a": 1_000]
        )

        #expect(plan.toEnd == ["1"])
        #expect(plan.toStart.map(\.scheduleKey) == ["a"])
        #expect(plan.started == ["a": 9_000_000])
    }

    @Test func forgetsTheKeysThatAreNoLongerWanted() {
        let plan = Plan(
            running: [],
            wanted: [wanted(state(), key: "b")],
            started: ["a": 1_000, "b": 1_000]
        )

        #expect(plan.started == ["b": 1_000])
    }

    @Test func endsADoubledActivity() {
        let plan = Plan(
            running: [running(state(), id: "1"), running(state(), id: "2")],
            wanted: [wanted(state())],
            started: ["a": 1_000]
        )

        #expect(plan.toEnd == ["2"])
    }

    @Test func updatesTheLanguage() {
        let plan = Plan(
            running: [running(state(languageTag: "en"))],
            wanted: [wanted(state(languageTag: "uk"))],
            started: ["a": 1_000]
        )

        #expect(plan.toUpdate.first?.state.languageTag == "uk")
    }
}
