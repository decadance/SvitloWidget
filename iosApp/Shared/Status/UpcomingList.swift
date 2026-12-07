import SwiftUI

/// "Upcoming outages": the outages still ahead, then a note about tomorrow; [limit] rows at most.
struct UpcomingList: View {
    let model: StatusModel
    let l10n: L10n
    var limit = StatusModel.maxUpcoming
    var compact = false

    var body: some View {
        let texts = StatusTexts(model, l10n: l10n)

        VStack(alignment: .leading, spacing: 6) {
            Text(l10n.text("upcoming_title"))
                .font(.footnote.weight(.semibold))
                .foregroundStyle(.secondary)

            ForEach(Array(model.upcoming.prefix(limit).enumerated()), id: \.offset) { _, item in
                UpcomingRow(row: texts.upcomingRow(item), compact: compact)
                    .padding(.horizontal, 12)
                    .padding(.vertical, compact ? 5 : 8)
                    .background(
                        .quaternary,
                        in: RoundedRectangle(cornerRadius: 12, style: .continuous)
                    )
            }
        }
    }
}

#Preview("Light") {
    UpcomingList(model: .previewOn, l10n: .previewEnglish)
        .padding()
}

#Preview("Dark") {
    UpcomingList(model: .previewOn, l10n: .previewUkrainian)
        .padding()
        .preferredColorScheme(.dark)
}
