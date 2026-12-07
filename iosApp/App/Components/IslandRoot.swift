import SwiftUI

/// The root every island wraps its content in: it reports the content's height to Compose and
/// leaves keyboard avoidance to the Compose side.
struct IslandRoot<Content: View>: View {
    let report: (Double) -> Void
    @ViewBuilder let content: Content

    var body: some View {
        content
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height in
                report(Double(height))
            }
            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading)
            .ignoresSafeArea(.keyboard)
    }
}
