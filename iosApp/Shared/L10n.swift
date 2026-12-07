import Foundation

/// Texts in the in-app language, never the process's own: extensions don't share AppleLanguages.
struct L10n: Equatable {
    static let ukrainian = "uk"
    static let english = "en"

    let language: String

    /// "" is the system language: Ukrainian stays Ukrainian, anything else reads English.
    init(languageTag: String) {
        switch languageTag {
        case Self.ukrainian, Self.english:
            language = languageTag
        default:
            let preferred = Locale.preferredLanguages.first.map(Locale.init(identifier:))
            let system = preferred?.language.languageCode?.identifier

            language = system == Self.ukrainian ? Self.ukrainian : Self.english
        }
    }

    func text(_ key: String, _ arguments: CVarArg...) -> String {
        let format = Self.bundle(for: language).localizedString(forKey: key, value: key, table: nil)

        guard !arguments.isEmpty else { return format }

        return String(format: format, locale: Locale(identifier: language), arguments: arguments)
    }

    /// "5 December" / "5 грудня": Kyiv's calendar date in the app language.
    func dayMonth(year: Int, month: Int, day: Int) -> String {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = Self.kyiv

        let components = DateComponents(calendar: calendar, year: year, month: month, day: day)
        guard let date = components.date else { return "\(day).\(month)" }

        let formatter = DateFormatter()
        formatter.locale = Locale(identifier: language)
        formatter.timeZone = Self.kyiv
        formatter.dateFormat = "d MMMM"

        return formatter.string(from: date)
    }

    /// "2 h", "30 min" or "2 h 30 min", like the Android widget.
    func duration(minutes: Int) -> String {
        let hours = minutes / Self.minutesPerHour
        let restMinutes = minutes % Self.minutesPerHour

        if restMinutes == 0 { return text("dur_h", hours) }
        if hours == 0 { return text("dur_m", minutes) }

        return text("dur_hm", hours, restMinutes)
    }

    /// The address's own name, or "Address N" while it has none.
    func placeName(_ name: String, id: Int) -> String {
        name.isEmpty ? text("place_default", id) : name
    }

    private static let minutesPerHour = 60
    private static let kyiv = TimeZone(identifier: "Europe/Kyiv") ?? .current

    private static let bundles: [String: Bundle] = Dictionary(
        uniqueKeysWithValues: [ukrainian, english].map { language in
            let path = Bundle.main.path(forResource: language, ofType: "lproj")

            return (language, path.flatMap(Bundle.init(path:)) ?? .main)
        }
    )

    private static func bundle(for language: String) -> Bundle {
        bundles[language] ?? .main
    }
}
