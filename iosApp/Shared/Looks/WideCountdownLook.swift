import SwiftUI

/// The medium widget's wide countdown: header, a big countdown and today's bar.
struct WideCountdownLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        VStack(alignment: .leading, spacing: 4) {
            HStack(spacing: 10) {
                PowerBadge(power: model.power, configured: model.configured, diameter: 40)

                VStack(alignment: .leading, spacing: 0) {
                    Text(texts.status)
                        .font(.title3.weight(.medium))
                        .lineLimit(1)
                        .minimumScaleFactor(Self.minimumScale)
                        .widgetAccentable()

                    Text(texts.subtitle)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }

                Spacer(minLength: 0)

                WidgetRefreshButton(label: l10n.text("refresh"), diameter: 34)
            }

            Spacer(minLength: 0)

            Text(texts.label)
                .font(.caption)
                .foregroundStyle(.secondary)
                .lineLimit(1)

            LookCountdown(
                model: model,
                idle: texts.time,
                font: .system(size: 34),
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
    WideCountdownLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 332, height: 138)
        .padding()
}

#Preview("Off, dark") {
    WideCountdownLook(model: .previewOffMismatch, l10n: .previewUkrainian, style: .standard)
        .frame(width: 332, height: 138)
        .padding()
        .preferredColorScheme(.dark)
}
