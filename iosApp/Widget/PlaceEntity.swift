import AppIntents
import SvitlografCore

/// An address the widget can show, picked in the widget's Edit menu.
struct PlaceEntity: AppEntity {
    static let typeDisplayRepresentation = TypeDisplayRepresentation(name: "widget_place")
    static let defaultQuery = PlaceQuery()

    let id: Int
    let name: String

    var displayRepresentation: DisplayRepresentation {
        DisplayRepresentation(title: "\(name)")
    }

    init(_ place: Place) {
        id = Int(place.id)
        name = L10n(languageTag: AppGroup.shared.languageTag).placeName(place.name, id: id)
    }
}

struct PlaceQuery: EntityQuery {
    func entities(for identifiers: [Int]) async throws -> [PlaceEntity] {
        places().filter { identifiers.contains($0.id) }
    }

    func suggestedEntities() async throws -> [PlaceEntity] {
        places()
    }

    /// The address selected in the app.
    func defaultResult() async -> PlaceEntity? {
        let selected = Int(AppleStatus.shared.selectedPlaceId)

        return places().first { $0.id == selected }
    }

    private func places() -> [PlaceEntity] {
        AppleStatus.shared.places().map(PlaceEntity.init)
    }
}
