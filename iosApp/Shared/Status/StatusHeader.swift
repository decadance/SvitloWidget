import SwiftUI

/// The line under the status: the address and group, and when the data was fetched.
struct StatusHeader: View {
    let model: StatusModel
    let l10n: L10n
    var font: Font = .subheadline

    var body: some View {
        Text(StatusTexts(model, l10n: l10n).subtitle)
            .font(font)
            .foregroundStyle(.secondary)
            .lineLimit(1)
    }
}

#Preview("Light") {
    StatusHeader(model: .previewOn, l10n: .previewEnglish)
        .padding()
}

#Preview("Dark, stale") {
    StatusHeader(model: .previewStale, l10n: .previewUkrainian)
        .padding()
        .preferredColorScheme(.dark)
}
