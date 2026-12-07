import SwiftUI
import WidgetKit

/// The bolt on a circle in the power's colours; crossed out while the power is off. Tinted
/// widgets recolour everything, so there it is a primary bolt on a faint circle.
struct PowerBadge: View {
    let power: StatusModel.PowerState
    let configured: Bool
    let diameter: CGFloat

    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        let palette = PowerPalette.of(power, configured: configured)
        let tinted = renderingMode != .fullColor
        let icon = tinted ? AnyShapeStyle(.primary) : AnyShapeStyle(palette.content)
        let circle = tinted
            ? AnyShapeStyle(.primary.opacity(Self.tintedOpacity))
            : AnyShapeStyle(palette.container)

        Image(systemName: power == .off ? "bolt.slash.fill" : "bolt.fill")
            .font(.system(size: diameter * Self.iconScale, weight: .semibold))
            .foregroundStyle(icon)
            .frame(width: diameter, height: diameter)
            .background(circle, in: Circle())
    }

    private static let iconScale: CGFloat = 0.46
    private static let tintedOpacity = 0.25
}

/// The bolt alone, crossed out while the power is off; in the power's colour in full colour,
/// otherwise primary, which tinted and vibrant widgets recolour.
struct PowerBolt: View {
    let power: StatusModel.PowerState
    let configured: Bool
    let size: CGFloat

    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        let palette = PowerPalette.of(power, configured: configured)
        let style = renderingMode == .fullColor ? AnyShapeStyle(palette.bar) : AnyShapeStyle(.primary)

        Image(systemName: power == .off ? "bolt.slash.fill" : "bolt.fill")
            .font(.system(size: size, weight: .semibold))
            .foregroundStyle(style)
            .widgetAccentable()
    }
}

#Preview("Light") {
    HStack {
        PowerBadge(power: .on, configured: true, diameter: 44)
        PowerBadge(power: .off, configured: true, diameter: 44)
        PowerBadge(power: .unknown, configured: false, diameter: 44)
    }
    .padding()
}

#Preview("Dark") {
    HStack {
        PowerBadge(power: .on, configured: true, diameter: 44)
        PowerBadge(power: .off, configured: true, diameter: 44)
        PowerBadge(power: .unknown, configured: false, diameter: 44)
    }
    .padding()
    .preferredColorScheme(.dark)
}

#Preview("Bolts") {
    HStack {
        PowerBolt(power: .on, configured: true, size: 24)
        PowerBolt(power: .off, configured: true, size: 24)
        PowerBolt(power: .unknown, configured: false, size: 24)
    }
    .padding()
}
