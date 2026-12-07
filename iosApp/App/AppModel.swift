import SwiftUI
import SvitlografUi
import UserNotifications

/// What the native shell keeps: navigation, alerts, the in-app language and the sync.
@MainActor
final class AppModel: ObservableObject {
    static let privacyAddress = "https://beta.decadance.me/svitlograf/privacy.html"

    /// The notification delegate reaches the model through this.
    static weak var current: AppModel?

    private static let staleAfterMs: Double = 15 * 60 * 1000

    let inbox = AppInbox()
    let components = NativeComponentFactory()
    let coordinator = SyncCoordinator()
    private(set) lazy var shell = AppShellBridge(model: self)

    @Published var path: [Route] = []
    @Published var alert: AppAlert?
    @Published var privacyShown = false
    @Published var languageTag = AppGroup.shared.languageTag

    private(set) var notificationsAllowed = false

    init() {
        Self.current = self

        #if DEBUG
        resetAnnouncements()
        GlassSupport.applyLaunchArgument()
        #endif

        performPendingQuickAction()

        Task { await refreshAuthorization() }
    }

    func open(url: URL) {
        guard url.scheme == "svitlograf", url.host == "place",
              let placeId = Int32(url.lastPathComponent) else { return }

        inbox.openPlace(placeId: placeId)
    }

    func openPlace(_ placeId: Int) {
        inbox.openPlace(placeId: Int32(placeId))
    }

    func becameActive() async {
        performPendingQuickAction()

        await refreshAuthorization()
        inbox.refresh()

        if feedIsStale {
            await coordinator.sync()
        } else {
            await coordinator.rescheduleReminders()
            SyncCoordinator.reloadWidgets()
        }
    }

    func backgroundSync() async {
        await coordinator.sync()
        SyncCoordinator.scheduleBackgroundRefresh()
    }

    func syncNow() {
        Task { await coordinator.sync() }
    }

    /// Runs the quick action that launched the app, once the screen can take it.
    private func performPendingQuickAction() {
        guard let item = QuickActions.pending else { return }

        QuickActions.pending = nil
        _ = QuickActions.perform(item)
    }

    func rescheduleReminders() {
        Task { await coordinator.rescheduleReminders() }
    }

    func refreshLive() {
        Task {
            await LiveActivities.refresh()
            // The debug card's "shown" line reads what the refresh recorded.
            inbox.refresh()
        }
    }

    #if DEBUG
    /// `-resetSeen YES` makes the next sync announce every published day as new: it empties the
    /// seen days and forgets the etag and the fetch time, so the feed is fetched again.
    private func resetAnnouncements() {
        guard UserDefaults.standard.bool(forKey: "resetSeen"),
              let defaults = UserDefaults(suiteName: AppGroup.shared.ID) else { return }

        for key in defaults.dictionaryRepresentation().keys where key.hasPrefix("seen_") {
            defaults.set("{}", forKey: key)
        }

        defaults.removeObject(forKey: "etag")
        defaults.removeObject(forKey: "fetched_at")
    }
    #endif

    /// The feed is missing or older than a background refresh interval.
    private var feedIsStale: Bool {
        let ageMs = Date().timeIntervalSince1970 * 1000 - Double(AppGroup.shared.prefs.fetchedAt)

        return !AppGroup.shared.feedStorage.exists() || ageMs > Self.staleAfterMs
    }

    func refreshAuthorization() async {
        let settings = await UNUserNotificationCenter.current().notificationSettings()

        switch settings.authorizationStatus {
        case .authorized, .provisional, .ephemeral:
            notificationsAllowed = true
        default:
            notificationsAllowed = false
        }
    }
}
