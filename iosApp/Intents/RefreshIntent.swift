import AppIntents

/// The refresh button, the quick action and the App Shortcut: the app's sync. A live activity
/// intent runs in the app's process, so it can also start, update and end Live Activities.
struct RefreshIntent: LiveActivityIntent {
    static let title: LocalizedStringResource = "refresh"

    @MainActor
    func perform() async throws -> some IntentResult {
        await SyncCoordinator().sync()

        return .result()
    }
}
