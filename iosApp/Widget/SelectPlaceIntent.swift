import AppIntents
import WidgetKit

/// The widget's Edit menu: which address it shows, and its own look at each family's size.
struct SelectPlaceIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "widget_place"

    @Parameter(title: "widget_place")
    var place: PlaceEntity?

    @Parameter(title: "widget_look", default: .sameAsApp, optionsProvider: SmallLookOptions())
    var smallLook: LookOption

    @Parameter(title: "widget_look", default: .sameAsApp, optionsProvider: MediumLookOptions())
    var mediumLook: LookOption

    @Parameter(title: "widget_look", default: .sameAsApp, optionsProvider: LargeLookOptions())
    var largeLook: LookOption

    @Parameter(title: "widget_look", default: .sameAsApp, optionsProvider: CircleLookOptions())
    var circleLook: LookOption

    @Parameter(title: "widget_look", default: .sameAsApp, optionsProvider: RectangleLookOptions())
    var rectangleLook: LookOption

    /// Only the look of the family the widget is in shows in the menu.
    static var parameterSummary: some ParameterSummary {
        Switch(.widgetFamily) {
            Case(.systemSmall) { Summary { \.$place; \.$smallLook } }
            Case(.systemMedium) { Summary { \.$place; \.$mediumLook } }
            Case(.systemLarge) { Summary { \.$place; \.$largeLook } }
            Case(.accessoryCircular) { Summary { \.$place; \.$circleLook } }
            DefaultCase { Summary { \.$place; \.$rectangleLook } }
        }
    }

    /// The widget's own look at [family]; nil follows the app.
    func look(for family: LookFamily) -> LookKind? {
        switch family {
        case .small: return smallLook.kind
        case .medium: return mediumLook.kind
        case .large: return largeLook.kind
        case .lockCircle: return circleLook.kind
        case .lockRectangle: return rectangleLook.kind
        }
    }
}
