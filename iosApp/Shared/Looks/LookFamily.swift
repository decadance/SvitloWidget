import SwiftUI
import WidgetKit

/// The WidgetKit families that show looks; iPad's extra large and the StandBy ones don't.
enum LookFamily: Hashable, CaseIterable {
    case small, medium, large, lockCircle, lockRectangle

    init?(_ family: WidgetFamily) {
        switch family {
        case .systemSmall: self = .small
        case .systemMedium: self = .medium
        case .systemLarge: self = .large
        case .accessoryCircular: self = .lockCircle
        case .accessoryRectangular: self = .lockRectangle
        default: return nil
        }
    }

    var isAccessory: Bool {
        self == .lockCircle || self == .lockRectangle
    }

    /// The key of the family's name in the string catalog.
    var nameKey: String {
        switch self {
        case .small: return "family_small"
        case .medium: return "family_medium"
        case .large: return "family_large"
        case .lockCircle: return "family_lock_circle"
        case .lockRectangle: return "family_lock_rectangle"
        }
    }

    /// The widget's size on an iPhone 17 Pro, in points.
    var nominalSize: CGSize {
        switch self {
        case .small: return CGSize(width: 170, height: 170)
        case .medium: return CGSize(width: 364, height: 170)
        case .large: return CGSize(width: 364, height: 382)
        case .lockCircle: return CGSize(width: 76, height: 76)
        case .lockRectangle: return CGSize(width: 172, height: 76)
        }
    }

    var cornerRadius: CGFloat {
        switch self {
        case .small, .medium, .large: return 22
        case .lockCircle: return nominalSize.width / 2
        case .lockRectangle: return 12
        }
    }
}
