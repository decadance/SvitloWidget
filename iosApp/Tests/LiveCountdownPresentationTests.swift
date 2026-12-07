import Testing

@testable import Svitlograf

struct LiveCountdownPresentationTests {
    private func state(
        before: Bool,
        languageTag: String = "en"
    ) -> LiveCountdownAttributes.ContentState {
        LiveCountdownAttributes.ContentState(
            before: before,
            startMs: 1_800_000_000_000,
            endMs: 1_800_000_000_000 + 4 * 3_600_000,
            trackStartMs: 1_800_000_000_000 - 900_000,
            startTime: "14:00",
            endTime: "18:00",
            label: "Group 2.1",
            languageTag: languageTag
        )
    }

    @Test func beforeTheOutageCountsDownToItsStart() {
        let current = state(before: true)
        let presentation = LiveCountdownPresentation(state: current, isStale: false)

        #expect(presentation.title == "Power goes off at 14:00")
        #expect(!presentation.during)
        #expect(presentation.target == current.start)
        #expect(presentation.symbol == "bolt.fill")
    }

    @Test func theTitleFollowsTheLanguage() {
        let presentation = LiveCountdownPresentation(
            state: state(before: true, languageTag: "uk"),
            isStale: false
        )

        #expect(presentation.title == "Відключення о 14:00")
        #expect(presentation.hide == "Сховати")
    }

    @Test func duringTheOutageCountsDownToItsEnd() {
        let current = state(before: false)
        let presentation = LiveCountdownPresentation(state: current, isStale: false)

        #expect(presentation.title == "No power until 18:00")
        #expect(presentation.during)
        #expect(presentation.target == current.end)
        #expect(presentation.symbol == "bolt.slash.fill")
    }

    @Test func aStaleBeforeTurnsIntoTheOutageByItself() {
        let current = state(before: true)
        let presentation = LiveCountdownPresentation(state: current, isStale: true)

        #expect(presentation.title == "No power until 18:00")
        #expect(presentation.target == current.end)
    }

    @Test func theTextNamesTheScheduleAndTheOutage() {
        let presentation = LiveCountdownPresentation(state: state(before: true), isStale: false)

        #expect(presentation.text == "Group 2.1 · 14:00–18:00")
    }

    @Test func theStaleDateIsTheNextPhaseChange() {
        #expect(state(before: true).staleDate == state(before: true).start)
        #expect(state(before: false).staleDate == state(before: false).end)
    }
}
