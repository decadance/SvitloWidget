import SwiftUI

/// "Today: 03:30–10:30 · power 13 h", one line per day; [limit] days at most.
struct DayLinesView: View {
    let model: StatusModel
    let l10n: L10n
    var limit = 2

    var body: some View {
        let texts = StatusTexts(model, l10n: l10n)

        VStack(alignment: .leading, spacing: 2) {
            ForEach(model.days.prefix(limit), id: \.day) { line in
                Text(texts.dayLineText(line))
                    .font(.footnote)
                    .foregroundStyle(.secondary)
            }
        }
    }
}

#Preview("Light") {
    DayLinesView(model: .previewOn, l10n: .previewEnglish)
        .padding()
}

#Preview("Dark") {
    DayLinesView(model: .previewOn, l10n: .previewUkrainian)
        .padding()
        .preferredColorScheme(.dark)
}
