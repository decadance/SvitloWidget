import SwiftUI

/// The badge, the status and the actual state from the address's channel.
struct PowerStatusLine: View {
    let model: StatusModel
    let l10n: L10n
    var badgeDiameter: CGFloat = 44
    var statusFont: Font = .title3

    var body: some View {
        let texts = StatusTexts(model, l10n: l10n)

        HStack(spacing: 12) {
            PowerBadge(power: model.power, configured: model.configured, diameter: badgeDiameter)

            VStack(alignment: .leading, spacing: 2) {
                Text(texts.statusText)
                    .font(statusFont.weight(.semibold))
                    .lineLimit(1)

                if let fact = texts.factText {
                    Text(fact)
                        .font(.footnote)
                        .foregroundStyle(factStyle)
                        .lineLimit(1)
                }
            }
        }
    }

    private var factStyle: Color {
        model.fact?.mismatch == true ? PowerPalette.factMismatch : .secondary
    }
}

#Preview("Light") {
    VStack(alignment: .leading, spacing: 16) {
        PowerStatusLine(model: .previewOn, l10n: .previewEnglish)
        PowerStatusLine(model: .previewOffMismatch, l10n: .previewEnglish)
        PowerStatusLine(model: .previewUnconfigured, l10n: .previewEnglish)
    }
    .padding()
}

#Preview("Dark") {
    VStack(alignment: .leading, spacing: 16) {
        PowerStatusLine(model: .previewOn, l10n: .previewUkrainian)
        PowerStatusLine(model: .previewOffMismatch, l10n: .previewUkrainian)
        PowerStatusLine(model: .previewEmergency, l10n: .previewUkrainian)
    }
    .padding()
    .preferredColorScheme(.dark)
}
