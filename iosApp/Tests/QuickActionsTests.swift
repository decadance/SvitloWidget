import SvitlografUi
import Testing

@testable import Svitlograf

struct QuickActionsTests {
    private let english = L10n(languageTag: "en")
    private let ukrainian = L10n(languageTag: "uk")

    private func address(
        id: Int32,
        name: String,
        power: Power,
        until: String?
    ) -> AppShortcutPlan.Address {
        let place = Place(
            id: id,
            name: name,
            region: "odeska-oblast",
            group: "2.1",
            notifyChanges: true,
            notifyBefore: true,
            channel: nil
        )

        return AppShortcutPlan.Address(place: place, power: power, until: until)
    }

    private var addresses: [AppShortcutPlan.Address] {
        [
            address(id: 1, name: "Home", power: Power.on, until: "14:00"),
            address(id: 2, name: "", power: Power.off, until: nil)
        ]
    }

    @Test func addressesComeFirstThenRefreshAndTheMap() {
        let items = QuickActions.items(addresses: addresses, l10n: english)

        #expect(items.map(\.type) == [
            QuickActions.placeType,
            QuickActions.placeType,
            QuickActions.refreshType,
            QuickActions.mapType
        ])
        #expect(items[0].userInfo?["place"] as? Int == 1)
        #expect(items[1].userInfo?["place"] as? Int == 2)
    }

    @Test func anAddressNamesItsState() {
        let items = QuickActions.items(addresses: addresses, l10n: english)

        #expect(items[0].localizedTitle == "Home")
        #expect(items[0].localizedSubtitle == "on until 14:00")
        #expect(items[1].localizedTitle == english.text("place_default", 2))
        #expect(items[1].localizedSubtitle == english.text("power_off"))
    }

    @Test func theTextsFollowTheLanguage() {
        let items = QuickActions.items(addresses: addresses, l10n: ukrainian)

        #expect(items[0].localizedSubtitle == "є до 14:00")
        #expect(items[2].localizedTitle == "Оновити графіки")
        #expect(items[3].localizedTitle == "Мапа СвітлоБота")
    }

    @Test func withoutAddressesThereAreTwoItems() {
        let items = QuickActions.items(addresses: [], l10n: english)

        #expect(items.map(\.type) == [QuickActions.refreshType, QuickActions.mapType])
    }
}
