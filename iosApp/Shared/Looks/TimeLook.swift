import SwiftUI

/// The lock circle's time: the next switch's time under the bolt.
struct TimeLook: View {
    let model: StatusModel
    let l10n: L10n

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        ZStack {
            AccessoryBackdrop(shape: Circle())

            VStack(spacing: 0) {
                PowerBolt(power: model.power, configured: model.configured, size: 11)

                if !texts.untilWord.isEmpty {
                    Text(texts.untilWord)
                        .font(.caption2)
                        .lineLimit(1)
                        .minimumScaleFactor(Self.minimumScale)
                }

                Text(texts.time)
                    .font(.system(.title3, design: .rounded).weight(.semibold))
                    .lineLimit(1)
                    .minimumScaleFactor(Self.minimumScale)
            }
            .padding(.horizontal, 6)
        }
    }

    private static let minimumScale = 0.5
}

#Preview("On") {
    TimeLook(model: .previewOn, l10n: .previewEnglish)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
}

#Preview("Back tomorrow") {
    TimeLook(model: .previewUnconfigured, l10n: .previewUkrainian)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
        .environment(\.colorScheme, .dark)
}
