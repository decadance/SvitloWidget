import ActivityKit
import SwiftUI
import WidgetKit

/// The live countdown on the Lock Screen and in the Dynamic Island.
struct LiveCountdownActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: LiveCountdownAttributes.self) { context in
            LiveCountdownLockView(context: context)
                .activityBackgroundTint(nil)
        } dynamicIsland: { context in
            let presentation = LiveCountdownPresentation(
                state: context.state,
                isStale: context.isStale
            )

            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading) {
                    Image(systemName: presentation.symbol)
                        .foregroundStyle(presentation.tint)
                }

                DynamicIslandExpandedRegion(.trailing) {
                    countdown(presentation, font: .title3.weight(.semibold), width: Self.expanded)
                }

                DynamicIslandExpandedRegion(.center) {
                    Text(presentation.title)
                        .font(.headline)
                        .lineLimit(1)
                        .minimumScaleFactor(Self.minimumScale)
                }

                DynamicIslandExpandedRegion(.bottom) {
                    VStack(alignment: .leading, spacing: 6) {
                        Text(presentation.text)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                            .lineLimit(1)

                        ProgressView(timerInterval: track(context.state), countsDown: false) {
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
                        }
                        .foregroundStyle(presentation.tint)
                    }
                }
            } compactLeading: {
                Image(systemName: presentation.symbol)
                    .foregroundStyle(presentation.tint)
            } compactTrailing: {
                countdown(presentation, font: .footnote, width: Self.compact)
            } minimal: {
                Image(systemName: presentation.symbol)
                    .foregroundStyle(presentation.tint)
            }
            .widgetURL(URL(string: "svitlograf://place/\(context.attributes.placeId)"))
            .keylineTint(presentation.tint)
        }
    }

    private static let minimumScale = 0.7
    private static let expanded: CGFloat = 80
    private static let compact: CGFloat = 56

    private func countdown(
        _ presentation: LiveCountdownPresentation,
        font: Font,
        width: CGFloat
    ) -> some View {
        Text(timerInterval: presentation.countdown, countsDown: true)
            .font(font)
            .monospacedDigit()
            .multilineTextAlignment(.trailing)
            .frame(maxWidth: width, alignment: .trailing)
    }

    /// The lead time and the outage; a lower bound past the end would crash.
    private func track(_ state: LiveCountdownAttributes.ContentState) -> ClosedRange<Date> {
        min(state.trackStart, state.end)...state.end
    }
}

#if DEBUG
extension LiveCountdownAttributes {
    static let preview = LiveCountdownAttributes(scheduleKey: "odeska-oblast_2.1", placeId: 1)
}

extension LiveCountdownAttributes.ContentState {
    /// Power goes off in 12 minutes, for 4 hours.
    static var previewBefore: Self { preview(before: true, startsInMinutes: 12) }

    /// The outage began 40 minutes ago.
    static var previewDuring: Self { preview(before: false, startsInMinutes: -40) }

    private static func preview(before: Bool, startsInMinutes: Int) -> Self {
        let start = Date.now.addingTimeInterval(TimeInterval(startsInMinutes * 60))
        let end = start.addingTimeInterval(4 * 3600)

        return Self(
            before: before,
            startMs: start.milliseconds,
            endMs: end.milliseconds,
            trackStartMs: start.addingTimeInterval(-15 * 60).milliseconds,
            startTime: "14:00",
            endTime: "18:00",
            label: "Group 2.1",
            languageTag: "en"
        )
    }
}
#endif
