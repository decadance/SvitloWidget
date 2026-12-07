import SwiftUI

extension EnvironmentValues {
    /// The look is drawn in the app's look pager, not in a widget.
    @Entry var isLookPreview = false
}

/// The lock circle's ring: the share of the current state that has passed, and the countdown.
struct RingLook: View {
    let model: StatusModel
    let l10n: L10n

    @Environment(\.isLookPreview) private var isPreview

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        if let range = progressRange {
            if isPreview {
                previewRing(range, texts)
            } else {
                ProgressView(timerInterval: range, countsDown: false) {
                    EmptyView()
                } currentValueLabel: {
                    content(texts)
                }
                .progressViewStyle(.circular)
                .widgetAccentable()
            }
        } else {
            ZStack {
                AccessoryBackdrop(shape: Circle())

                content(texts)
            }
        }
    }

    /// In an app a circular `ProgressView(timerInterval:)` is an endless spinner, so the pager's
    /// preview draws the share passed itself, once a second.
    private func previewRing(_ range: ClosedRange<Date>, _ texts: LookTexts) -> some View {
        TimelineView(.periodic(from: .now, by: Self.previewTick)) { timeline in
            let total = range.upperBound.timeIntervalSince(range.lowerBound)
            let passed = timeline.date.timeIntervalSince(range.lowerBound)

            Gauge(value: min(max(passed / total, 0), 1)) {
                EmptyView()
            } currentValueLabel: {
                content(texts)
            }
            .gaugeStyle(.accessoryCircularCapacity)
        }
    }

    private static let previewTick: TimeInterval = 1

    private func content(_ texts: LookTexts) -> some View {
        VStack(spacing: 0) {
            PowerBolt(power: model.power, configured: model.configured, size: 13)

            LookCountdown(
                model: model,
                idle: texts.time,
                font: .system(size: 12, weight: .semibold)
            )
        }
        .padding(.horizontal, 6)
    }

    /// The run's start to its end, when both are known and in order.
    private var progressRange: ClosedRange<Date>? {
        guard model.configured, model.power != .unknown, let next = model.nextSwitch,
              next.since < next.date
        else { return nil }

        return next.since...next.date
    }
}

#Preview("On") {
    RingLook(model: .previewOn, l10n: .previewEnglish)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
}

#Preview("Not set up") {
    RingLook(model: .previewUnconfigured, l10n: .previewUkrainian)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}

#Preview("In the app") {
    RingLook(model: .previewOn, l10n: .previewEnglish)
        .environment(\.isLookPreview, true)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}
