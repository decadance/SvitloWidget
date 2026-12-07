import SwiftUI
import WidgetKit

extension TimelineStyle {
    /// Full colour keeps the power colours; tinted and vibrant modes recolour everything, so the
    /// bars tell on from off by opacity and the outages take the accent.
    static func widget(_ mode: WidgetRenderingMode) -> TimelineStyle {
        switch mode {
        case .fullColor:
            return .standard
        default:
            return TimelineStyle(
                onColor: .primary.opacity(0.3),
                offColor: .primary,
                markerColor: .primary,
                offAccentable: true
            )
        }
    }
}
