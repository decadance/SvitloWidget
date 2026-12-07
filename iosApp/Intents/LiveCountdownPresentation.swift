import SwiftUI

/// What a Live Activity says for one content state, in the state's language. The Before phase
/// turns into the During one by itself once the system marks the content stale at the outage
/// start, as no push can change it.
struct LiveCountdownPresentation {
    let during: Bool
    let title: String
    let text: String
    let hide: String
    /// The moment the countdown runs to.
    let target: Date
    let symbol: String
    let tint: Color

    init(state: LiveCountdownAttributes.ContentState, isStale: Bool) {
        let l10n = L10n(languageTag: state.languageTag)

        during = !state.before || isStale
        title = during
            ? l10n.text("live_during_title", state.endTime)
            : l10n.text("live_before_title", state.startTime)
        text = l10n.text("live_text", state.label, state.startTime, state.endTime)
        hide = l10n.text("live_hide")
        target = during ? state.end : state.start
        symbol = during ? "bolt.slash.fill" : "bolt.fill"
        tint = during ? PowerPalette.off.bar : PowerPalette.on.bar
    }

    /// The countdown's range: a lower bound past the upper one would crash, so a target in the
    /// past counts down from itself.
    var countdown: ClosedRange<Date> {
        let now = Date.now

        return now...max(now, target)
    }
}
