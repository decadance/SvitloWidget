import UIKit

/// Receives the quick action chosen while the app is running; one that launches it comes to the
/// app delegate.
final class SceneDelegate: NSObject, UIWindowSceneDelegate {
    func windowScene(
        _ windowScene: UIWindowScene,
        performActionFor shortcutItem: UIApplicationShortcutItem,
        completionHandler: @escaping (Bool) -> Void
    ) {
        Task { @MainActor in
            completionHandler(QuickActions.perform(shortcutItem))
        }
    }
}
