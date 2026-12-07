import SwiftUI

/// The lock rectangle's status: the badge, the status, and the next switch with its countdown.
struct StatusLook: View {
    let model: StatusModel
    let l10n: L10n

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        HStack(spacing: 8) {
            PowerBadge(power: model.power, configured: model.configured, diameter: 30)

            VStack(alignment: .leading, spacing: 1) {
                Text(texts.status)
                    .font(.headline)
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)
                    .widgetAccentable()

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
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private static let minimumScale = 0.6
}

#Preview("On") {
    StatusLook(model: .previewOn, l10n: .previewEnglish)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}

#Preview("Off") {
    StatusLook(model: .previewOffMismatch, l10n: .previewUkrainian)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}
