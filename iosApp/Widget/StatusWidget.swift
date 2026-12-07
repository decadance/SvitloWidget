import SwiftUI
import WidgetKit

struct StatusWidget: Widget {
    static let kind = "StatusWidget"

    /// The gallery's name and description follow the system language: WidgetKit reads them once,
    /// not when the in-app language changes. The widgets themselves follow the in-app language.
    var body: some WidgetConfiguration {
        AppIntentConfiguration(
            kind: Self.kind,
            intent: SelectPlaceIntent.self,
            provider: StatusProvider()
        ) { entry in
            StatusWidgetView(entry: entry)
        }
        .configurationDisplayName("app_name")
        .description("widget_desc")
        .supportedFamilies([
            .systemSmall,
            .systemMedium,
            .systemLarge,
            .accessoryCircular,
            .accessoryRectangular
        ])
    }
}
