import SwiftUI

/// The live countdown to the next switch; without one, [idle] (nothing when nil). A timer text
/// grows to the full width, so it is placed with [alignment] inside what the parent gives it.
struct LookCountdown: View {
    let model: StatusModel
    let idle: String?
    let font: Font
    var alignment: Alignment = .center

    var body: some View {
        Group {
            if let next = countdownTarget {
                Text(timerInterval: model.date...next, countsDown: true)
                    .monospacedDigit()
            } else if let idle {
                Text(idle)
            }
        }
        .font(font)
        .lineLimit(1)
        .minimumScaleFactor(Self.minimumScale)
        .multilineTextAlignment(alignment == .trailing ? .trailing : .center)
        .frame(maxWidth: .infinity, alignment: alignment)
    }

    private static let minimumScale = 0.5

    /// A range with the end before the start would crash, so a switch in the past has none.
    private var countdownTarget: Date? {
        guard model.configured, model.power != .unknown, let next = model.nextSwitch else {
            return nil
        }

        return next.date > model.date ? next.date : nil
    }
}

#Preview("Light") {
    VStack {
        LookCountdown(model: .previewOn, idle: "—", font: .title2)
        LookCountdown(model: .previewUnconfigured, idle: "—", font: .title2)
    }
    .padding()
}

#Preview("Dark") {
    LookCountdown(model: .previewOffMismatch, idle: "—", font: .largeTitle)
        .padding()
        .preferredColorScheme(.dark)
}
