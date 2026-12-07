import SwiftUI

/// The small widget's dial: today as a ring with the countdown inside.
struct DialLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        ZStack {
            if let today = model.timeline.first(where: { $0.day == .today }) {
                DayDial(
                    off: today.off,
                    nowMinute: model.nowMinute,
                    style: style,
                    lineWidth: Self.lineWidth
                )
            }

            VStack(spacing: 2) {
                PowerBolt(power: model.power, configured: model.configured, size: 18)

                LookCountdown(
                    model: model,
                    idle: texts.time,
                    font: .title2.weight(.medium)
                )

                Text(texts.until)
                    .font(.caption)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)
            }
            .padding(.horizontal, Self.lineWidth + 6)
        }
    }

    private static let lineWidth: CGFloat = 12
    private static let minimumScale = 0.6
}

#Preview("On") {
    DialLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
}

#Preview("Not set up, dark") {
    DialLook(model: .previewUnconfigured, l10n: .previewUkrainian, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
        .preferredColorScheme(.dark)
}
