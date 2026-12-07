#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

extension L10n {
    /// "Group 2.1", or "Home, Work · group 2.1" when the user follows several addresses.
    func scheduleLabel(_ label: ScheduleLabel) -> String {
        guard label.manyPlaces else { return text("group_fmt", label.group) }

        let names = label.places
            .map { place in placeName(place.name, id: Int(place.id)) }
            .joined(separator: ", ")

        return names + " · " + text("group_lower", label.group)
    }
}
