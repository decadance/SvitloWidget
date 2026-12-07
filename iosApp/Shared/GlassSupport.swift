import Foundation

/// Every Liquid Glass decision checks `#available(iOS 26, *)` and this: in a DEBUG build
/// `-forceLegacyGlass YES` makes the app and the Share sheet take their iOS 18 look on iOS 26, so
/// the fallback can be seen without an iOS 18 simulator.
enum GlassSupport {
    static let appGroup = "group.app.svitlograf"
    static let flagKey = "debug_force_legacy_glass"

    static var forcesFallback: Bool {
        #if DEBUG
        UserDefaults(suiteName: appGroup)?.bool(forKey: flagKey) ?? false
        #else
        false
        #endif
    }

    /// The app copies its launch argument to the App Group, where the extensions can read it. A
    /// launch without the argument clears it, so the flag never outlives one run.
    static func applyLaunchArgument() {
        #if DEBUG
        UserDefaults(suiteName: appGroup)?.set(
            UserDefaults.standard.bool(forKey: "forceLegacyGlass"),
            forKey: flagKey
        )
        #endif
    }
}
