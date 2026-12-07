import SvitlografUi
import UIKit

/// The Home Screen quick actions (the app icon's long-press menu): each configured address with
/// its state, then Refresh and the map. The shared `AppShortcutPlan` picks the addresses, as on
/// Android.
enum QuickActions {
    static let placeType = "app.svitlograf.place"
    static let refreshType = "app.svitlograf.refresh"
    static let mapType = "app.svitlograf.map"

    /// A quick action that launched the app before the screen was ready.
    static var pending: UIApplicationShortcutItem?

    /// The menu for [addresses]; the pure part, for tests.
    static func items(
        addresses: [AppShortcutPlan.Address],
        l10n: L10n
    ) -> [UIApplicationShortcutItem] {
        let places = addresses.map { address in
            UIApplicationShortcutItem(
                type: placeType,
                localizedTitle: l10n.placeName(address.place.name, id: Int(address.place.id)),
                localizedSubtitle: subtitle(address, l10n: l10n),
                icon: UIApplicationShortcutIcon(systemImageName: symbol(address.power)),
                userInfo: ["place": NSNumber(value: address.place.id)]
            )
        }

        let refresh = UIApplicationShortcutItem(
            type: refreshType,
            localizedTitle: l10n.text("sc_refresh_long"),
            localizedSubtitle: nil,
            icon: UIApplicationShortcutIcon(systemImageName: "arrow.clockwise")
        )
        let map = UIApplicationShortcutItem(
            type: mapType,
            localizedTitle: l10n.text("sc_map_long"),
            localizedSubtitle: nil,
            icon: UIApplicationShortcutIcon(systemImageName: "map")
        )

        return places + [refresh, map]
    }

    /// Republishes the menu for the stored addresses; it follows every change that reloads the
    /// widgets.
    @MainActor
    static func update() {
        let addresses = AppleShortcuts.shared.addresses(nowMs: Date.now.milliseconds)
        let l10n = L10n(languageTag: AppGroup.shared.languageTag)

        UIApplication.shared.shortcutItems = items(addresses: addresses, l10n: l10n)
    }

    /// Does what [item] asks. Before the screen exists the item waits in [pending].
    @MainActor
    static func perform(_ item: UIApplicationShortcutItem) -> Bool {
        guard let model = AppModel.current else {
            pending = item

            return true
        }

        switch item.type {
        case placeType:
            guard let placeId = item.userInfo?["place"] as? Int else { return false }

            model.openPlace(placeId)
        case refreshType:
            model.inbox.shortcut(shortcut: SvitlografUi.AppShortcut.refresh)
        case mapType:
            model.inbox.shortcut(shortcut: SvitlografUi.AppShortcut.map)
        default:
            return false
        }

        return true
    }

    /// "on until 14:00", "off until 18:00", or just the state without a next switch.
    private static func subtitle(_ address: AppShortcutPlan.Address, l10n: L10n) -> String {
        switch (StatusModel.PowerState(address.power), address.until) {
        case (.on, let until?): return l10n.text("sc_on_until", until)
        case (.off, let until?): return l10n.text("sc_off_until", until)
        case (.on, nil): return l10n.text("power_on")
        case (.off, nil): return l10n.text("power_off")
        case (.unknown, _): return l10n.text("power_unknown")
        }
    }

    private static func symbol(_ power: Power) -> String {
        switch StatusModel.PowerState(power) {
        case .on: return "bolt.fill"
        case .off: return "bolt.slash.fill"
        case .unknown: return "questionmark.circle"
        }
    }
}
