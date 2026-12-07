import SwiftUI
import WidgetKit

/// The interactive refresh: runs the sync in the widget.
struct WidgetRefreshButton: View {
    let label: String
    var diameter: CGFloat = 28

    var body: some View {
        Button(intent: RefreshIntent()) {
            Image(systemName: "arrow.clockwise")
                .font(.system(size: diameter * Self.iconScale, weight: .semibold))
                .frame(width: diameter, height: diameter)
                .background(.quaternary, in: Circle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(label)
    }

    private static let iconScale: CGFloat = 0.45
}

#Preview("Refresh") {
    WidgetRefreshButton(label: "Refresh").padding()
}

#Preview("Refresh dark") {
    WidgetRefreshButton(label: "Refresh", diameter: 36).padding().preferredColorScheme(.dark)
}
