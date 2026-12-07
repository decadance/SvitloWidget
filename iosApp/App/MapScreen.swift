import SwiftUI

/// The SvitloBot map pushed over the settings screen; a tapped channel comes back as a link.
struct MapScreen: View {
    let l10n: L10n
    let onChannel: (String) -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(l10n.text("sb_map_hint"))
                .font(.footnote)
                .foregroundStyle(.secondary)
                .padding(.horizontal)
                .padding(.vertical, 8)

            MapWebView(onChannel: onChannel)
                .ignoresSafeArea(edges: .bottom)
        }
        .navigationTitle(l10n.text("sb_map_title"))
        .navigationBarTitleDisplayMode(.inline)
    }
}

#Preview("Map") {
    NavigationStack {
        MapScreen(l10n: L10n(languageTag: "en"), onChannel: { _ in })
    }
}

#Preview("Map dark uk") {
    NavigationStack {
        MapScreen(l10n: L10n(languageTag: "uk"), onChannel: { _ in })
    }
    .preferredColorScheme(.dark)
}
