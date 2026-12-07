/// A screen pushed on top of the settings screen.
enum Route: Hashable {
    case map
}

/// A native alert the app shows over the settings screen.
enum AppAlert: Identifiable, Hashable {
    case badChannelLink
    /// How to add a widget; of one family when the look pager asked for its size.
    case addWidgetHelp(LookFamily?)

    var id: Self { self }
}
