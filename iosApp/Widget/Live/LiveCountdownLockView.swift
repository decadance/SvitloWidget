import ActivityKit
import SwiftUI
import WidgetKit

/// The Lock Screen (and banner) view of a live countdown: the title, a big countdown to the
/// outage or to its end, the progress along the lead time and the outage, and Hide.
struct LiveCountdownLockView: View {
    let context: ActivityViewContext<LiveCountdownAttributes>

    var body: some View {
        let presentation = LiveCountdownPresentation(
            state: context.state,
            isStale: context.isStale
        )

        VStack(alignment: .leading, spacing: 6) {
            HStack(spacing: 8) {
                Image(systemName: presentation.symbol)
                    .foregroundStyle(presentation.tint)

                Text(presentation.title)
                    .font(.headline)
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)

                Spacer(minLength: 0)

                Text(timerInterval: presentation.countdown, countsDown: true)
                    .font(.title2.weight(.semibold))
                    .monospacedDigit()
                    .multilineTextAlignment(.trailing)
                    .frame(maxWidth: Self.countdownWidth, alignment: .trailing)
            }

            Text(presentation.text)
                .font(.footnote)
                .foregroundStyle(.secondary)
                .lineLimit(1)

            ProgressView(timerInterval: track, countsDown: false) {
                EmptyView()
            } currentValueLabel: {
                EmptyView()
            }
            .tint(presentation.tint)

            Button(
                intent: HideLiveIntent(
                    scheduleKey: context.attributes.scheduleKey,
                    startMs: Int(context.state.startMs)
                )
            ) {
                Text(presentation.hide)
                    .font(.footnote.weight(.medium))
            }
            .buttonStyle(.plain)
            .foregroundStyle(presentation.tint)
        }
        .padding(16)
    }

    private static let minimumScale = 0.7
    private static let countdownWidth: CGFloat = 120

    /// The lead time and the outage; a lower bound past the end would crash.
    private var track: ClosedRange<Date> {
        let end = context.state.end

        return min(context.state.trackStart, end)...end
    }
}

#if DEBUG
#Preview("Lock screen", as: .content, using: LiveCountdownAttributes.preview) {
    LiveCountdownActivity()
} contentStates: {
    LiveCountdownAttributes.ContentState.previewBefore
    LiveCountdownAttributes.ContentState.previewDuring
}
#endif
