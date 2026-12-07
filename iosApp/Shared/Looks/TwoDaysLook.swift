import SwiftUI

/// The small widget's two days: a status chip, today's and tomorrow's bars, and the countdown.
struct TwoDaysLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        VStack(alignment: .leading, spacing: 6) {
            chip(texts)

            dayRow(texts.today, day: .today, texts: texts)

            dayRow(texts.tomorrow, day: .tomorrow, texts: texts)

            Spacer(minLength: 0)

            HStack(spacing: 4) {
                Text(texts.until)
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)

                if model.nextSwitch != nil {
                    LookCountdown(model: model, idle: nil, font: .footnote, alignment: .leading)
                }
            }
            .font(.footnote)
            .foregroundStyle(.secondary)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private static let minimumScale = 0.6
    private static let chipOpacity = 0.15

    private func chip(_ texts: LookTexts) -> some View {
        HStack(spacing: 6) {
            PowerBadge(power: model.power, configured: model.configured, diameter: 24)

            Text(texts.status)
                .font(.caption.weight(.semibold))
                .lineLimit(1)
                .minimumScaleFactor(Self.minimumScale)
                .widgetAccentable()
        }
        .padding(.trailing, 8)
        .background(.tint.opacity(Self.chipOpacity), in: Capsule())
    }

    private func dayRow(_ name: String, day: StatusModel.Day, texts: LookTexts) -> some View {
        VStack(alignment: .leading, spacing: 2) {
            Text(name)
                .font(.caption2)
                .foregroundStyle(.secondary)

            if let timeline = model.timeline.first(where: { $0.day == day }) {
                TimelineBar(
                    off: timeline.off,
                    nowMinute: day == .today ? model.nowMinute : nil,
                    style: style.with(barHeight: 8, showHourScale: false)
                )
            } else {
                Text(l10n.text("no_schedule_yet"))
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                    .frame(height: style.barHeight)
            }
        }
    }
}

#Preview("On") {
    TwoDaysLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
}

#Preview("No tomorrow, dark") {
    TwoDaysLook(model: .previewNoMoreToday, l10n: .previewUkrainian, style: .standard)
        .frame(width: 138, height: 138)
        .padding()
        .preferredColorScheme(.dark)
}
