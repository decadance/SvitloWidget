import SwiftUI

/// The app's status card: header, status, countdown, timeline bars and the day lines.
struct StatusCard: View {
    let model: StatusModel
    let l10n: L10n

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            PowerStatusLine(model: model, l10n: l10n)

            StatusHeader(model: model, l10n: l10n)

            CountdownPill(model: model, l10n: l10n)

            if model.configured {
                TimelineBars(days: model.timeline, nowMinute: model.nowMinute, l10n: l10n)

                DayLinesView(model: model, l10n: l10n)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(16)
        .background(
            Color(.secondarySystemGroupedBackground),
            in: RoundedRectangle(cornerRadius: Self.cornerRadius, style: .continuous)
        )
    }

    private static let cornerRadius: CGFloat = 20
}

#Preview("Light") {
    StatusCard(model: .previewOn, l10n: .previewEnglish)
        .padding()
        .background(Color(.systemGroupedBackground))
}

#Preview("Dark, off") {
    StatusCard(model: .previewOffMismatch, l10n: .previewUkrainian)
        .padding()
        .background(Color(.systemGroupedBackground))
        .preferredColorScheme(.dark)
}

#Preview("Unconfigured") {
    StatusCard(model: .previewUnconfigured, l10n: .previewEnglish)
        .padding()
        .background(Color(.systemGroupedBackground))
}
