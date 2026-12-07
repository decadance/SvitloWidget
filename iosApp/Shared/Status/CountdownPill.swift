import SwiftUI

/// The countdown in a capsule; with no switch time known, the reason why.
struct CountdownPill: View {
    let model: StatusModel
    let l10n: L10n
    var short = false
    var compact = false
    var fillsWidth = false

    var body: some View {
        let texts = StatusTexts(model, l10n: l10n)

        Group {
            if let next = model.nextSwitch, let label = texts.countdownLabel(short: short) {
                CountdownText(label: label, from: model.date, until: next.date)
            } else if let idle = texts.idleText {
                Text(idle)
            }
        }
        .font(compact ? .footnote : .subheadline)
        .frame(maxWidth: fillsWidth ? .infinity : nil, alignment: .leading)
        .padding(.horizontal, compact ? 12 : 14)
        .padding(.vertical, compact ? 5 : 8)
        .background(.tint.opacity(Self.tintOpacity), in: Capsule())
    }

    private static let tintOpacity = 0.15
}

#Preview("Light") {
    VStack(alignment: .leading, spacing: 12) {
        CountdownPill(model: .previewOn, l10n: .previewEnglish)
        CountdownPill(model: .previewOn, l10n: .previewEnglish, short: true)
        CountdownPill(model: .previewUnconfigured, l10n: .previewEnglish)
    }
    .padding()
}

#Preview("Dark") {
    VStack(alignment: .leading, spacing: 12) {
        CountdownPill(model: .previewOffMismatch, l10n: .previewUkrainian)
        CountdownPill(model: .previewNoMoreToday, l10n: .previewUkrainian)
    }
    .padding()
    .preferredColorScheme(.dark)
}
