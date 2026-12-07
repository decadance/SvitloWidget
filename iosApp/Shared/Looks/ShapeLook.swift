import SwiftUI

/// The lock circle's tile: the bolt over the countdown.
struct ShapeLook: View {
    let model: StatusModel
    let l10n: L10n

    var body: some View {
        let texts = LookTexts(model, l10n: l10n)

        ZStack {
            AccessoryBackdrop(shape: Circle())

            VStack(spacing: 0) {
                PowerBolt(power: model.power, configured: model.configured, size: 16)

                LookCountdown(
                    model: model,
                    idle: texts.time,
                    font: .system(size: 13, weight: .semibold)
                )
            }
            .padding(.horizontal, 4)
        }
    }
}

#Preview("On") {
    ShapeLook(model: .previewOn, l10n: .previewEnglish)
        .frame(width: 76, height: 76)
        .padding()
        .background(.black)
}

#Preview("Off, not set up") {
    HStack {
        ShapeLook(model: .previewOffMismatch, l10n: .previewUkrainian)
            .frame(width: 76, height: 76)

        ShapeLook(model: .previewUnconfigured, l10n: .previewEnglish)
            .frame(width: 76, height: 76)
    }
    .padding()
    .background(.black)
    .environment(\.colorScheme, .dark)
}
