#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

extension LookKind {
    init(_ look: WidgetLook) {
        switch look {
        case WidgetLook.shape: self = .shape
        case WidgetLook.ring: self = .ring
        case WidgetLook.time: self = .time
        case WidgetLook.status: self = .status
        case WidgetLook.countdownBar: self = .countdownBar
        case WidgetLook.pill: self = .pill
        case WidgetLook.dial: self = .dial
        case WidgetLook.countdown: self = .countdown
        case WidgetLook.twoDays: self = .twoDays
        case WidgetLook.wideCountdown: self = .wideCountdown
        case WidgetLook.wideDial: self = .wideDial
        case WidgetLook.bigCountdown: self = .bigCountdown
        case WidgetLook.countdownPill: self = .countdownPill
        // day, column, bar and noBackground have no iOS size, so Kotlin never resolves them for
        // an iOS family.
        default: self = .classic
        }
    }

    var kotlin: WidgetLook {
        switch self {
        case .shape: return WidgetLook.shape
        case .ring: return WidgetLook.ring
        case .time: return WidgetLook.time
        case .status: return WidgetLook.status
        case .countdownBar: return WidgetLook.countdownBar
        case .pill: return WidgetLook.pill
        case .dial: return WidgetLook.dial
        case .countdown: return WidgetLook.countdown
        case .twoDays: return WidgetLook.twoDays
        case .wideCountdown: return WidgetLook.wideCountdown
        case .wideDial: return WidgetLook.wideDial
        case .classic: return WidgetLook.classic
        case .bigCountdown: return WidgetLook.bigCountdown
        case .countdownPill: return WidgetLook.countdownPill
        }
    }
}

extension LookFamily {
    init(_ family: AppleWidgetFamily) {
        switch family {
        case AppleWidgetFamily.small: self = .small
        case AppleWidgetFamily.medium: self = .medium
        case AppleWidgetFamily.large: self = .large
        case AppleWidgetFamily.lockCircle: self = .lockCircle
        default: self = .lockRectangle
        }
    }

    var kotlin: AppleWidgetFamily {
        switch self {
        case .small: return AppleWidgetFamily.small
        case .medium: return AppleWidgetFamily.medium
        case .large: return AppleWidgetFamily.large
        case .lockCircle: return AppleWidgetFamily.lockCircle
        case .lockRectangle: return AppleWidgetFamily.lockRectangle
        }
    }
}
