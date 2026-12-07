import Testing

@testable import Svitlograf

struct LookTextsTests {
    private let english = L10n(languageTag: "en")
    private let ukrainian = L10n(languageTag: "uk")

    @Test func aNextSwitchGivesTheCountdownTexts() {
        let texts = LookTexts(.previewOn, l10n: english)

        #expect(texts.until == "until 14:00")
        #expect(texts.untilWord == "until")
        #expect(texts.twoLine == "Off at\n14:00")
        #expect(texts.time == "14:00")
    }

    @Test func theTextsFollowTheLanguage() {
        let texts = LookTexts(.previewOn, l10n: ukrainian)

        #expect(texts.until == "до 14:00")
        #expect(texts.untilWord == "до")
        #expect(texts.twoLine == "Вимкнуть\nо 14:00")
    }

    @Test func powerBackSaysOnAt() {
        let texts = LookTexts(.previewOffMismatch, l10n: english)

        #expect(texts.twoLine == "On at\n18:00")
        #expect(texts.time == "18:00")
    }

    @Test func aSwitchTomorrowSaysSo() {
        let texts = LookTexts(.previewOffTomorrow, l10n: english)

        #expect(texts.until == "until 06:00 tmrw")
        #expect(texts.untilWord == "until tmrw")
        #expect(texts.time == "06:00")
    }

    @Test func withoutASwitchTheIdleTextFillsIn() {
        let texts = LookTexts(.previewUnconfigured, l10n: english)

        #expect(texts.label == english.text("setup_hint"))
        #expect(texts.twoLine == english.text("setup_hint"))
        #expect(texts.until == english.text("setup_hint"))
        #expect(texts.untilWord.isEmpty)
        #expect(texts.time == "—")
    }

    @Test func todaysIntervalsHaveTheirOwnLine() {
        #expect(LookTexts(.previewOn, l10n: english).intervals == "Today: 03:30–10:30, 14:00–18:00")
        #expect(LookTexts(.previewUnconfigured, l10n: english).intervals == nil)
    }
}
