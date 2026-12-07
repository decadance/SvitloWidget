import SwiftUI

@main
struct SvitlografApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) private var delegate
    @StateObject private var model = AppModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView(model: model)
        }
        .backgroundTask(.appRefresh(SyncCoordinator.taskId)) {
            await model.backgroundSync()
        }
        .onChange(of: scenePhase) { _, phase in
            switch phase {
            case .active:
                Task { await model.becameActive() }
            case .background:
                SyncCoordinator.scheduleBackgroundRefresh()
                QuickActions.update()
            default:
                break
            }
        }
    }
}
