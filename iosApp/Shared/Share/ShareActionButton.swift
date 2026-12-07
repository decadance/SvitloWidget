import SwiftUI

/// Attach while the channel is waiting for an address, Done once it has been attached.
struct ShareActionButton: View {
    let state: ShareModel.State
    let l10n: L10n
    let onAttach: () -> Void
    let onDone: () -> Void

    var body: some View {
        switch state {
        case .ready:
            Button(l10n.text("share_attach"), action: onAttach)
                .modifier(ProminentButton())
        case .result:
            Button(l10n.text("share_done"), action: onDone)
                .modifier(ProminentButton())
        case .loading, .noLink, .attaching:
            Button(l10n.text("share_attach"), action: onAttach)
                .disabled(true)
        }
    }
}

/// Glass on iOS 26, a filled button before.
private struct ProminentButton: ViewModifier {
    func body(content: Content) -> some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            content.buttonStyle(.glassProminent)
        } else {
            content.buttonStyle(.borderedProminent)
        }
    }
}

#Preview("Attach") {
    ShareActionButton(
        state: .ready(channel: "svitlobot_odesa"),
        l10n: L10n(languageTag: "en"),
        onAttach: {},
        onDone: {}
    )
    .padding()
}

#Preview("Done dark") {
    ShareActionButton(
        state: .result(channel: "svitlobot_odesa", lines: ["Group 2.1"]),
        l10n: L10n(languageTag: "uk"),
        onAttach: {},
        onDone: {}
    )
    .padding()
    .preferredColorScheme(.dark)
}
