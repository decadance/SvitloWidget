import ActivityKit
import SvitlografUi
import UIKit
import UserNotifications

/// What only the Swift app can do for the Compose screen. Kotlin calls it on the main thread.
final class AppShellBridge: NSObject, AppShell {
    private weak var model: AppModel?

    init(model: AppModel) {
        self.model = model
    }

    var notificationsAllowed: Bool {
        MainActor.assumeIsolated { model?.notificationsAllowed ?? false }
    }

    var debugTools: Bool {
        #if DEBUG
        true
        #else
        false
        #endif
    }

    var liveActivitiesAllowed: Bool {
        ActivityAuthorizationInfo().areActivitiesEnabled
    }

    func requestNotifications(onResult: @escaping () -> Void) {
        Task { @MainActor in
            _ = try? await UNUserNotificationCenter.current()
                .requestAuthorization(options: [.alert, .sound, .badge])
            await model?.refreshAuthorization()
            onResult()
        }
    }

    func openNotificationSettings() {
        guard let url = URL(string: UIApplication.openNotificationSettingsURLString) else { return }

        UIApplication.shared.open(url)
    }

    func openAppSettings() {
        guard let url = URL(string: UIApplication.openSettingsURLString) else { return }

        UIApplication.shared.open(url)
    }

    func syncNow() {
        MainActor.assumeIsolated { model?.syncNow() }
    }

    func reloadWidgets() {
        MainActor.assumeIsolated { SyncCoordinator.reloadWidgets() }
    }

    func rescheduleReminders() {
        MainActor.assumeIsolated { model?.rescheduleReminders() }
    }

    func refreshLive() {
        MainActor.assumeIsolated { model?.refreshLive() }
    }

    func languageChanged() {
        MainActor.assumeIsolated {
            model?.languageTag = AppGroup.shared.languageTag
            model?.rescheduleReminders()
            SyncCoordinator.reloadWidgets()
        }
    }

    func openMap() {
        MainActor.assumeIsolated { model?.path.append(.map) }
    }

    func openPrivacy() {
        MainActor.assumeIsolated { model?.privacyShown = true }
    }

    func showAddWidgetHelp(family: AppleWidgetFamily?) {
        MainActor.assumeIsolated { model?.alert = .addWidgetHelp(family.map { LookFamily($0) }) }
    }

    func showBadChannelLink() {
        MainActor.assumeIsolated { model?.alert = .badChannelLink }
    }
}
