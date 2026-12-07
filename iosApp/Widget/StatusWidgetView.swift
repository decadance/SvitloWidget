import SwiftUI
import WidgetKit

/// Draws the entry's look; tapping anywhere opens the app on the address.
struct StatusWidgetView: View {
    let entry: StatusEntry

    @Environment(\.widgetRenderingMode) private var renderingMode

    var body: some View {
        LookView(
            kind: entry.look,
            model: entry.model,
            l10n: L10n(languageTag: entry.model.languageTag),
            style: TimelineStyle.widget(renderingMode)
        )
        .containerBackground(.fill.tertiary, for: .widget)
        .widgetURL(URL(string: "svitlograf://place/\(entry.model.placeId)"))
    }
}

#Preview("Dial", as: .systemSmall) {
    StatusWidget()
} timeline: {
    StatusEntry(.previewOn, look: .dial)
    StatusEntry(.previewOffMismatch, look: .countdown)
    StatusEntry(.previewUnconfigured, look: .twoDays)
}

#Preview("Wide dial", as: .systemMedium) {
    StatusWidget()
} timeline: {
    StatusEntry(.previewOn, look: .wideDial)
    StatusEntry(.previewEmergency, look: .classic)
}

#Preview("Big countdown", as: .systemLarge) {
    StatusWidget()
} timeline: {
    StatusEntry(.previewOn, look: .bigCountdown)
    StatusEntry(.previewOffMismatch, look: .countdownPill)
}

#Preview("Ring", as: .accessoryCircular) {
    StatusWidget()
} timeline: {
    StatusEntry(.previewOn, look: .ring)
    StatusEntry(.previewOffMismatch, look: .shape)
    StatusEntry(.previewOn, look: .time)
}

#Preview("Countdown bar", as: .accessoryRectangular) {
    StatusWidget()
} timeline: {
    StatusEntry(.previewOn, look: .countdownBar)
    StatusEntry(.previewOffMismatch, look: .status)
    StatusEntry(.previewOn, look: .pill)
}
