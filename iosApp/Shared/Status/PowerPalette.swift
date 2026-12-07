import SwiftUI

/// The power colours: the Android `PowerColors` and widget bar tones, light and dark.
struct PowerPalette {
    let container: Color
    let content: Color
    let bar: Color

    static let on = PowerPalette(
        container: Color("PowerOnContainer"),
        content: Color("PowerOnContent"),
        bar: Color("PowerOnBar")
    )

    static let off = PowerPalette(
        container: Color("PowerOffContainer"),
        content: Color("PowerOffContent"),
        bar: Color("PowerOffBar")
    )

    static let unknown = PowerPalette(
        container: Color("PowerUnknownContainer"),
        content: Color("PowerUnknownContent"),
        bar: Color("PowerUnknownContent")
    )

    static let factMismatch = Color("FactMismatch")

    static func of(_ power: StatusModel.PowerState, configured: Bool) -> PowerPalette {
        guard configured else { return unknown }

        switch power {
        case .on: return on
        case .off: return off
        case .unknown: return unknown
        }
    }
}
