import SwiftUI

/// The native shell: a navigation bar over the Compose settings screen, the map, the alerts and
/// the privacy page.
struct RootView: View {
    @ObservedObject var model: AppModel

    var body: some View {
        let l10n = L10n(languageTag: model.languageTag)

        NavigationStack(path: $model.path) {
            ComposeScreen(model: model)
                .ignoresSafeArea(edges: .bottom)
                .navigationTitle(l10n.text("app_name"))
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button(action: model.syncNow) {
                            Image(systemName: "arrow.clockwise")
                        }
                        .accessibilityLabel(l10n.text("refresh"))
                    }
                }
                .navigationDestination(for: Route.self) { _ in
                    MapScreen(l10n: l10n, onChannel: attach)
                }
        }
        .alert(
            title(of: model.alert, l10n),
            isPresented: alertShown,
            presenting: model.alert
        ) { _ in
            Button(l10n.text("ok")) {}
        } message: { alert in
            if let message = message(of: alert, l10n) { Text(message) }
        }
        .sheet(isPresented: $model.privacyShown) {
            if let url = URL(string: AppModel.privacyAddress) {
                SafariView(url: url).ignoresSafeArea()
            }
        }
        .onOpenURL(perform: model.open)
    }

    private var alertShown: Binding<Bool> {
        Binding(
            get: { model.alert != nil },
            set: { shown in
                if !shown { model.alert = nil }
            }
        )
    }

    private func attach(_ link: String) {
        model.inbox.channelLink(text: link)
        model.path.removeAll()
    }

    private func title(of alert: AppAlert?, _ l10n: L10n) -> String {
        switch alert {
        case .badChannelLink: l10n.text("sb_bad_link")
        case .addWidgetHelp: l10n.text("add_widget_title")
        case nil: ""
        }
    }

    private func message(of alert: AppAlert, _ l10n: L10n) -> String? {
        switch alert {
        case .badChannelLink: nil
        case .addWidgetHelp(nil): l10n.text("add_widget_ios")
        case .addWidgetHelp(let family?):
            l10n.text(
                family.isAccessory ? "add_widget_lock_fmt" : "add_widget_size_fmt",
                l10n.text(family.nameKey)
            )
        }
    }
}
