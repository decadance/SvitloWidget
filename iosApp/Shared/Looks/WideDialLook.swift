import SwiftUI

/// The medium widget's wide dial: today as a ring on the left, status and countdown on the right.
struct WideDialLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        HStack(spacing: 14) {
            ZStack {
                if let today = model.timeline.first(where: { $0.day == .today }) {
                    DayDial(
                        off: today.off,
                        nowMinute: model.nowMinute,
                        style: style,
                        lineWidth: Self.lineWidth
                    )
                }

                PowerBolt(power: model.power, configured: model.configured, size: 26)
            }
            .frame(width: Self.dialSize, height: Self.dialSize)

            VStack(alignment: .leading, spacing: 2) {
                Text(texts.status)
                    .font(.title3.weight(.medium))
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)
                    .widgetAccentable()

                Text(texts.label)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)

                LookCountdown(
                    model: model,
                    idle: texts.time,
                    font: .title.weight(.medium),
                    alignment: .leading
                )

                if let intervals = texts.intervals {
                    Text(intervals)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(2)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private static let lineWidth: CGFloat = 12
    private static let dialSize: CGFloat = 120
    private static let minimumScale = 0.7
}

#Preview("On") {
    WideDialLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 332, height: 138)
        .padding()
}

#Preview("Off, dark") {
    WideDialLook(model: .previewOffMismatch, l10n: .previewUkrainian, style: .standard)
        .frame(width: 332, height: 138)
        .padding()
        .preferredColorScheme(.dark)
}
