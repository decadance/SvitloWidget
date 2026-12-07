import SwiftUI
import WidgetKit

/// The tile behind a Lock Screen widget: the system's own in the widget, a faint stand-in where
/// the app previews the widget in full colour.
struct AccessoryBackdrop<Backdrop: Shape>: View {
    let shape: Backdrop

    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        if renderingMode == .fullColor {
            shape.fill(.white.opacity(Self.previewOpacity))
        } else {
            AccessoryWidgetBackground()
                .clipShape(shape)
        }
    }

    private static var previewOpacity: Double { 0.18 }
}

#Preview("Circle") {
    AccessoryBackdrop(shape: Circle())
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
}
