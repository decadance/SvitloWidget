import AppIntents
import SvitlografCore

/// A look to pick in the widget's Edit menu: the app's own, or one of the family's looks.
enum LookOption: String, AppEnum {
    case sameAsApp
    case shape, ring, time
    case status, countdownBar, pill
    case dial, countdown, twoDays
    case wideCountdown, wideDial, classic
    case bigCountdown, countdownPill

    static let typeDisplayRepresentation = TypeDisplayRepresentation(name: "widget_look")

    static let caseDisplayRepresentations: [LookOption: DisplayRepresentation] = [
        .sameAsApp: "look_same_as_app",
        .shape: "look_shape",
        .ring: "look_ring",
        .time: "look_time",
        .status: "look_status",
        .countdownBar: "look_countdown",
        .pill: "look_pill",
        .dial: "look_dial",
        .countdown: "look_countdown",
        .twoDays: "look_two_days",
        .wideCountdown: "look_countdown",
        .wideDial: "look_dial",
        .classic: "look_classic",
        .bigCountdown: "look_big_countdown",
        .countdownPill: "look_pill"
    ]

    init(_ kind: LookKind) {
        self = LookOption(rawValue: kind.rawValue) ?? .sameAsApp
    }

    /// The look this option names; nil for "Same as in the app".
    var kind: LookKind? {
        LookKind(rawValue: rawValue)
    }
}

/// The options one family's parameter offers: "Same as in the app" and the family's looks.
protocol FamilyLookOptions: DynamicOptionsProvider {
    static var family: LookFamily { get }
}

extension FamilyLookOptions {
    func results() async throws -> [LookOption] {
        [.sameAsApp] + AppleLooks.shared.looks(family: Self.family.kotlin)
            .map { LookOption(LookKind($0)) }
    }

    func defaultResult() async -> LookOption? {
        .sameAsApp
    }
}

struct SmallLookOptions: FamilyLookOptions {
    static let family = LookFamily.small
}

struct MediumLookOptions: FamilyLookOptions {
    static let family = LookFamily.medium
}

struct LargeLookOptions: FamilyLookOptions {
    static let family = LookFamily.large
}

struct CircleLookOptions: FamilyLookOptions {
    static let family = LookFamily.lockCircle
}

struct RectangleLookOptions: FamilyLookOptions {
    static let family = LookFamily.lockRectangle
}
