import SvitlografUi
import Testing

@testable import Svitlograf

struct NoticePosterTests {
    private let poster = NoticePoster()
    private let place = Place(
        id: 4,
        name: "Home",
        region: "odeska-oblast",
        group: "2.1",
        notifyChanges: true,
        notifyBefore: true,
        channel: nil
    )

    private func region(emergency: Bool = false) -> Region {
        Region(
            id: "odeska-oblast",
            nameUk: "Одеська область",
            nameEn: "Odesa Region",
            emergency: emergency,
            groups: [:]
        )
    }

    private func newDay(manyPlaces: Bool) -> AnnouncementScheduleChanged {
        let day = Kotlinx_datetimeLocalDate(year: 2030, month: 1, day: 5)

        return AnnouncementScheduleChanged(
            schedule: FollowedSchedule(
                key: "odeska-oblast_2.1",
                region: "odeska-oblast",
                group: "2.1",
                places: [place]
            ),
            region: region(),
            changes: [ScheduleChange.NewDay(date: day)],
            manyPlaces: manyPlaces
        )
    }

    @Test func newScheduleNoticeNamesTheGroupAndTheDay() {
        let notice = poster.content(for: newDay(manyPlaces: false), l10n: L10n(languageTag: "en"))

        #expect(notice?.identifier == "changes_4")
        #expect(notice?.title == "New schedule · Group 2.1")
        #expect(notice?.body == "5 January: no outages")
        #expect(notice?.placeId == 4)
    }

    @Test func manyPlacesNameTheAddressInTheTitle() {
        let notice = poster.content(for: newDay(manyPlaces: true), l10n: L10n(languageTag: "en"))

        #expect(notice?.title == "New schedule · Home · group 2.1")
    }

    @Test func emergencyNoticeNamesTheRegionInTheLanguage() {
        let english = poster.content(
            for: AnnouncementEmergency(region: region(), on: true),
            l10n: L10n(languageTag: "en")
        )
        let ukrainian = poster.content(
            for: AnnouncementEmergency(region: region(), on: false),
            l10n: L10n(languageTag: "uk")
        )

        #expect(english?.identifier == "emergency_odeska-oblast")
        #expect(english?.title == "Emergency outages")
        #expect(english?.body.contains("Odesa Region") == true)
        #expect(ukrainian?.body.contains("Одеська область") == true)
    }
}
