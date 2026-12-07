import SwiftUI

/// The lock rectangle's pill: the bolt, the switch time and the countdown on a capsule.
struct PillLook: View {
    let model: StatusModel
    let l10n: L10n

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        HStack(spacing: 8) {
            PowerBolt(power: model.power, configured: model.configured, size: 18)
                .frame(width: 34, height: 34)
                .background(.white.opacity(Self.boltOpacity), in: Circle())

            VStack(alignment: .leading, spacing: 0) {
                Text(texts.until)
                    .font(.caption.weight(.medium))
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)

                LookCountdown(model: model, idle: nil, font: .headline, alignment: .leading)
            }
        }
        .padding(.horizontal, 8)
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
        .background(.fill.secondary, in: Capsule())
    }

    private static let boltOpacity = 0.15
    private static let minimumScale = 0.6
}

#Preview("On") {
    PillLook(model: .previewOn, l10n: .previewEnglish)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}

#Preview("Off") {
    PillLook(model: .previewOffMismatch, l10n: .previewUkrainian)
        .frame(width: 172, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}
