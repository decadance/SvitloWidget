import SwiftUI

/// The small widget's countdown: status, the next switch, a big countdown and today's bar.
struct CountdownLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 8) {
                PowerBadge(power: model.power, configured: model.configured, diameter: 34)

                Text(texts.status)
                    .font(.headline)
                    .lineLimit(2)
                    .minimumScaleFactor(Self.minimumScale)
                    .widgetAccentable()
            }

            Spacer(minLength: 0)

            Text(texts.label)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)
                .minimumScaleFactor(Self.minimumScale)

            LookCountdown(
                model: model,
                idle: texts.time,
                font: .system(size: 30, weight: .medium),
                alignment: .leading
            )

            Spacer(minLength: 0)

            if let today = model.timeline.first(where: { $0.day == .today }) {
                TimelineBar(
                    off: today.off,
                    nowMinute: model.nowMinute,
                    style: style.with(barHeight: 12, showHourScale: false)
                )
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private static let minimumScale = 0.7
}

#Preview("On") {
    CountdownLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
}

#Preview("Off, dark") {
    CountdownLook(model: .previewOffMismatch, l10n: .previewUkrainian, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
        .preferredColorScheme(.dark)
}
