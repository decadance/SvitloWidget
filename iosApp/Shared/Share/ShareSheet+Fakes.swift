// Fakes for previews and tests.

extension Array where Element == PlaceOption {
    static let previewOne = [PlaceOption(id: 1, name: "Odesa")]

    static let previewTwo = [
        PlaceOption(id: 1, name: "Odesa"),
        PlaceOption(id: 2, name: "Parents' flat")
    ]
}

extension Array where Element == String {
    static let previewResult = [
        "SvitloBot Desantnyi, Bylv",
        "Power is on now, since 08:30",
        "Bot's schedule: Odesa Oblast, Group 2.1"
    ]
}
