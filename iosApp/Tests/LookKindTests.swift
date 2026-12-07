import SvitlografUi
import Testing
import WidgetKit

@testable import Svitlograf

struct LookKindTests {
    @Test func everyLookOfEveryFamilyMapsToAKindAndBack() {
        for family in AppleWidgetFamily.entries {
            for look in AppleLooks.shared.looks(family: family) {
                #expect(LookKind(look).kotlin == look, "\(family): \(look)")
            }
        }
    }

    @Test func eachFamilyOffersItsLooks() {
        func kinds(_ family: AppleWidgetFamily) -> [LookKind] {
            AppleLooks.shared.looks(family: family).map { LookKind($0) }
        }

        #expect(kinds(.small) == [.dial, .countdown, .twoDays])
        #expect(kinds(.medium) == [.wideCountdown, .wideDial, .classic])
        #expect(kinds(.large) == [.bigCountdown, .countdownPill])
        #expect(kinds(.lockCircle) == [.shape, .ring, .time])
        #expect(kinds(.lockRectangle) == [.status, .countdownBar, .pill])
    }

    @Test func widgetFamiliesMapToLookFamilies() {
        #expect(LookFamily(.systemSmall) == .small)
        #expect(LookFamily(.systemMedium) == .medium)
        #expect(LookFamily(.systemLarge) == .large)
        #expect(LookFamily(.accessoryCircular) == .lockCircle)
        #expect(LookFamily(.accessoryRectangular) == .lockRectangle)
        #expect(LookFamily(.accessoryInline) == nil)
        #expect(LookFamily(.systemExtraLarge) == nil)
    }

    @Test func lookFamiliesMatchTheKotlinOnes() {
        for family in LookFamily.allCases {
            #expect(LookFamily(family.kotlin) == family)
        }

        #expect(LookFamily.small.kotlin.sizeClass == WidgetSizeClass.s22)
        #expect(LookFamily.medium.kotlin.sizeClass == WidgetSizeClass.s42)
        #expect(LookFamily.large.kotlin.sizeClass == WidgetSizeClass.s43)
        #expect(LookFamily.lockCircle.kotlin.sizeClass == WidgetSizeClass.s11)
        #expect(LookFamily.lockRectangle.kotlin.sizeClass == WidgetSizeClass.s21)
    }

    @Test func aLookOfAnotherFamilyKeepsTheApps() {
        let own = WidgetLook.day
        let resolved = AppleLooks.shared.resolve(family: .small, own: own)

        #expect(AppleLooks.shared.looks(family: .small).contains(resolved))
    }
}
