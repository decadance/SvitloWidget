import SwiftUI

/// One look, picked by its kind: the widget and the app's look previews draw the same views.
struct LookView: View {
    let kind: LookKind
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle

    var body: some View {
        switch kind {
        case .shape: ShapeLook(model: model, l10n: l10n)
        case .ring: RingLook(model: model, l10n: l10n)
        case .time: TimeLook(model: model, l10n: l10n)
        case .status: StatusLook(model: model, l10n: l10n)
        case .countdownBar: CountdownBarLook(model: model, l10n: l10n, style: style)
        case .pill: PillLook(model: model, l10n: l10n)
        case .dial: DialLook(model: model, l10n: l10n, style: style)
        case .countdown: CountdownLook(model: model, l10n: l10n, style: style)
        case .twoDays: TwoDaysLook(model: model, l10n: l10n, style: style)
        case .wideCountdown: WideCountdownLook(model: model, l10n: l10n, style: style)
        case .wideDial: WideDialLook(model: model, l10n: l10n, style: style)
        case .classic: MediumWidgetView(model: model, l10n: l10n, style: style)
        case .countdownPill: LargeWidgetView(model: model, l10n: l10n, style: style)
        case .bigCountdown:
            LargeWidgetView(model: model, l10n: l10n, style: style, bigCountdown: true)
        }
    }
}

#Preview("Small looks") {
    HStack {
        ForEach([LookKind.dial, .countdown, .twoDays], id: \.self) { kind in
            LookView(kind: kind, model: .previewOn, l10n: .previewEnglish, style: .standard)
                .frame(width: 138, height: 138)
        }
    }
    .padding()
}
