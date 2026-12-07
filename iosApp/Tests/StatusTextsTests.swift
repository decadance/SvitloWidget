import Testing

@testable import Svitlograf

struct StatusTextsTests {
    private let english = L10n(languageTag: "en")
    private let ukrainian = L10n(languageTag: "uk")

    private func texts(_ model: StatusModel, _ l10n: L10n) -> StatusTexts {
        StatusTexts(model, l10n: l10n)
    }

    @Test func titleNamesTheGroup() {
        #expect(texts(.previewOn, english).title == "Group 2.1")
        #expect(texts(.previewOn, ukrainian).title == "Черга 2.1")
    }

    @Test func titleNamesTheAddressWithSeveralAddresses() {
        #expect(texts(.previewOffMismatch, english).title == "Odesa · group 2.1")
    }

    @Test func unconfiguredShowsTheAppNameAndSetup() {
        let model = StatusModel.previewUnconfigured

        #expect(texts(model, english).title == english.text("app_name"))
        #expect(texts(model, english).statusText == english.text("power_setup"))
        #expect(texts(model, english).idleText == english.text("setup_hint"))
    }

    @Test func subtitleMarksAStaleFetch() {
        #expect(texts(.previewOn, english).subtitle == "Group 2.1 · updated 13:09")
        #expect(texts(.previewStale, english).subtitle == "Group 2.1 · ⚠ updated 11:52")
        #expect(texts(.previewStale, ukrainian).subtitle == "Черга 2.1 · ⚠ оновлено 11:52")
    }

    @Test func statusTextFollowsThePower() {
        #expect(texts(.previewOn, english).statusText == "Power is on")
        #expect(texts(.previewOn, ukrainian).statusText == "Світло є")
        #expect(texts(.previewOffMismatch, english).statusText == english.text("power_off"))
    }

    @Test func countdownLabelsSayWhatSwitches() {
        let long = texts(.previewOn, english).countdownLabel(short: false)
        let short = texts(.previewOn, english).countdownLabel(short: true)

        #expect(long == "Off at 14:00 · in ")
        #expect(short == "until 14:00 · ")
        let back = texts(.previewOffMismatch, english).countdownLabel(short: false)

        #expect(back == "Back at 18:00 · in ")
    }

    @Test func nextChangeLineHasNoCountdown() {
        #expect(texts(.previewOn, english).nextChangeLine == "Off at 14:00")
        #expect(texts(.previewOn, ukrainian).nextChangeLine == "Вимкнуть о 14:00")
    }

    @Test func idleTextWhenNothingIsAhead() {
        let noMore = texts(.previewNoMoreToday, english)

        #expect(noMore.idleText == "Until midnight · tomorrow's schedule isn't out yet")
        #expect(noMore.countdownLabel(short: false) == nil)
    }

    @Test func emergencyBannerOnlyDuringAnEmergency() {
        let banner = texts(.previewEmergency, english).emergencyBanner

        #expect(banner == english.text("emergency_banner"))
        #expect(texts(.previewOn, english).emergencyBanner == nil)
    }

    @Test func factMarksAMismatchAndSkipsAMissingChannel() {
        #expect(texts(.previewOffMismatch, english).factText == "⚠ · actual: on 2 h 15 min")
        #expect(texts(.previewOn, english).factText == nil)
    }

    @Test func dayLineShowsOutagesAndThePowerTotal() {
        let line = StatusModel.previewOn.days[0]

        let today = texts(.previewOn, english).dayLineText(line)
        let sogodni = texts(.previewOn, ukrainian).dayLineText(line)

        #expect(today == "Today: 03:30–10:30, 14:00–18:00 · power 13 h")
        #expect(sogodni.hasPrefix("Сьогодні: 03:30–10:30"))
    }

    @Test func durationsFollowTheLanguage() {
        #expect(english.duration(minutes: 135) == "2 h 15 min")
        #expect(english.duration(minutes: 120) == "2 h")
        #expect(english.duration(minutes: 30) == "30 min")
        #expect(ukrainian.duration(minutes: 135) == "2 год 15 хв")
    }
}
