import Foundation

/// The looks the iOS families offer: the Swift twin of the `WidgetLook`s of `:shared` that iOS
/// has a widget size for. The raw value is the stored case name of the widget's Edit menu.
enum LookKind: String, CaseIterable {
    case shape, ring, time
    case status, countdownBar, pill
    case dial, countdown, twoDays
    case wideCountdown, wideDial, classic
    case bigCountdown, countdownPill

    /// The key of the look's name in the string catalog; the same name serves every size.
    var nameKey: String {
        switch self {
        case .shape: return "look_shape"
        case .ring: return "look_ring"
        case .time: return "look_time"
        case .status: return "look_status"
        case .countdownBar, .countdown, .wideCountdown: return "look_countdown"
        case .pill, .countdownPill: return "look_pill"
        case .dial, .wideDial: return "look_dial"
        case .twoDays: return "look_two_days"
        case .classic: return "look_classic"
        case .bigCountdown: return "look_big_countdown"
        }
    }
}
