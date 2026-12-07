import AppIntents

/// The App Shortcuts (Siri, Spotlight, the Action button): refresh the schedules, open the map.
struct SvitlografShortcuts: AppShortcutsProvider {
    static var appShortcuts: [AppShortcut] {
        AppShortcut(
            intent: RefreshIntent(),
            phrases: [
                "Refresh \(.applicationName)",
                "Update schedules in \(.applicationName)"
            ],
            shortTitle: "refresh",
            systemImageName: "arrow.clockwise"
        )

        AppShortcut(
            intent: OpenMapIntent(),
            phrases: ["Open the map in \(.applicationName)"],
            shortTitle: "sc_map",
            systemImageName: "map"
        )
    }
}
