import SwiftUI

/// How a button looks, mirroring the Compose `ButtonRole`.
enum IslandButtonRole {
    case filled, tonal, text, destructive, attention
}

/// The button style of a role: Liquid Glass on iOS 26, bordered styles before.
struct RoleButtonStyle: ViewModifier {
    let role: IslandButtonRole

    @ViewBuilder
    func body(content: Content) -> some View {
        switch role {
        case .filled, .attention:
            prominent(content)
        case .tonal:
            tonal(content)
        case .text:
            content.buttonStyle(.borderless)
        case .destructive:
            destructive(content)
        }
    }

    @ViewBuilder
    private func prominent(_ content: Content) -> some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            content.buttonStyle(.glassProminent)
        } else {
            content.buttonStyle(.borderedProminent)
        }
    }

    @ViewBuilder
    private func tonal(_ content: Content) -> some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            content.buttonStyle(.glass)
        } else {
            content.buttonStyle(.bordered)
        }
    }

    @ViewBuilder
    private func destructive(_ content: Content) -> some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            content.buttonStyle(.glass).tint(.red)
        } else {
            content.buttonStyle(.bordered).tint(.red)
        }
    }
}

extension View {
    func buttonRole(_ role: IslandButtonRole) -> some View {
        modifier(RoleButtonStyle(role: role))
    }
}
