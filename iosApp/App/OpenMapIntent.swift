import AppIntents
import UIKit

/// The App Shortcut that opens the SvitloBot map.
struct OpenMapIntent: AppIntent {
    static let title: LocalizedStringResource = "sc_map_long"
    static let openAppWhenRun = true

    @MainActor
    func perform() async throws -> some IntentResult {
        _ = QuickActions.perform(
            UIApplicationShortcutItem(type: QuickActions.mapType, localizedTitle: "")
        )

        return .result()
    }
}
