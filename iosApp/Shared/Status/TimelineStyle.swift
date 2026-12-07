import SwiftUI

/// How the timeline bars are coloured and sized; the widget swaps colours in tinted modes.
struct TimelineStyle {
    let onColor: Color
    let offColor: Color
    let markerColor: Color
    /// Mark the outage segments `widgetAccentable`, for tinted widgets.
    let offAccentable: Bool
    var barHeight: CGFloat = 14
    var showHourScale = true

    static let standard = TimelineStyle(
        onColor: PowerPalette.on.bar,
        offColor: PowerPalette.off.bar,
        markerColor: .primary,
        offAccentable: false
    )

    func with(barHeight: CGFloat, showHourScale: Bool) -> TimelineStyle {
        var style = self
        style.barHeight = barHeight
        style.showHourScale = showHourScale

        return style
    }
}
