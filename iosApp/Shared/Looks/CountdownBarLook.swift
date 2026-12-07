import SwiftUI

/// The lock rectangle's countdown over today's bar, with the switch time beside it.
struct CountdownBarLook: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)
        let barStyle = style.with(barHeight: Self.barHeight, showHourScale: false)
        let today = model.timeline.first { $0.day == .today }

        VStack(spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                LookCountdown(
                    model: model,
                    idle: texts.time,
                    font: .title3.weight(.medium),
                    alignment: .leading
                )

                Text(texts.twoLine)
                    .font(.caption2)
                    .multilineTextAlignment(.trailing)
                    .lineLimit(2)
                    .minimumScaleFactor(Self.minimumScale)
                    .fixedSize(horizontal: true, vertical: false)
            }

            if let today {
                TimelineBar(off: today.off, nowMinute: model.nowMinute, style: barStyle)
            } else {
                Color.clear.frame(height: barStyle.barHeight)
            }
        }
    }

    private static let barHeight: CGFloat = 8
    private static let minimumScale = 0.7
}

#Preview("On") {
    CountdownBarLook(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}

#Preview("Not set up") {
    CountdownBarLook(model: .previewUnconfigured, l10n: .previewUkrainian, style: .standard)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}
