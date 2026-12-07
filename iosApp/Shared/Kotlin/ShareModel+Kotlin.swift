#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

extension ShareModel {
    /// The model over the saved addresses, preset to the selected one.
    @MainActor
    static func production(l10n: L10n) -> ShareModel {
        let places = AppleStatus.shared.places().map { place in
            PlaceOption(id: Int(place.id), name: l10n.placeName(place.name, id: Int(place.id)))
        }

        return ShareModel(
            places: places,
            selectedId: Int(AppleStatus.shared.selectedPlaceId),
            attacher: KotlinChannelAttacher(l10n: l10n)
        )
    }
}
