import SwiftUI

/// One widget look at the size of its WidgetKit family, scaled to fill a stage: what a page of
/// the look pager shows. Compose can't scale a native view, so the scaling is done here.
struct LookPreviewView: View {
    let kind: LookKind
    let family: LookFamily
    let model: StatusModel
    let l10n: L10n
    let stage: CGSize

    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        let size = family.nominalSize
        let scale = min(
            (stage.width - Self.stageMarginX) / size.width,
            (stage.height - Self.stageMarginY) / size.height,
            Self.maxScale
        )

        LookView(kind: kind, model: model, l10n: l10n, style: .standard)
            .padding(family.isAccessory ? Self.accessoryPadding : Self.homePadding)
            .frame(width: size.width, height: size.height)
            .background(background, in: shape)
            .environment(\.colorScheme, family.isAccessory ? .dark : colorScheme)
            .environment(\.isLookPreview, true)
            .scaleEffect(max(scale, Self.minScale))
            .frame(width: stage.width, height: stage.height)
    }

    // These mirror the Compose look page: 20 dp each side of the stage, 18 dp above and below,
    // and a widget is never blown up past this.
    private static let stageMarginX: CGFloat = 40
    private static let stageMarginY: CGFloat = 36
    private static let maxScale: CGFloat = 2.2
    private static let minScale: CGFloat = 0.1
    private static let homePadding: CGFloat = 16
    private static let accessoryPadding: CGFloat = 6

    private var shape: RoundedRectangle {
        RoundedRectangle(cornerRadius: family.cornerRadius, style: .continuous)
    }

    /// A home widget's tile, or a stand-in for the Lock Screen behind an accessory one.
    private var background: Color {
        family.isAccessory ? Color.black.opacity(0.8) : Color(.secondarySystemGroupedBackground)
    }
}

#Preview("Small, light") {
    LookPreviewView(
        kind: .dial,
        family: .small,
        model: .previewOn,
        l10n: .previewEnglish,
        stage: CGSize(width: 330, height: 250)
    )
    .background(Color(.tertiarySystemGroupedBackground))
}

#Preview("Lock circle, dark") {
    LookPreviewView(
        kind: .ring,
        family: .lockCircle,
        model: .previewOn,
        l10n: .previewUkrainian,
        stage: CGSize(width: 330, height: 250)
    )
    .background(Color(.tertiarySystemGroupedBackground))
    .preferredColorScheme(.dark)
}

#Preview("Medium, dark") {
    LookPreviewView(
        kind: .wideDial,
        family: .medium,
        model: .previewOffMismatch,
        l10n: .previewEnglish,
        stage: CGSize(width: 330, height: 250)
    )
    .background(Color(.tertiarySystemGroupedBackground))
    .preferredColorScheme(.dark)
}
