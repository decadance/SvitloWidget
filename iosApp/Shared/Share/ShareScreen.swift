import SwiftUI

/// Connects the share sheet to its model.
struct ShareScreen: View {
    @ObservedObject var model: ShareModel
    let l10n: L10n
    let onClose: () -> Void

    var body: some View {
        ShareSheet(
            state: model.state,
            places: model.places,
            selectedId: $model.selectedId,
            l10n: l10n,
            onAttach: { Task { await model.attach() } },
            onClose: onClose
        )
    }
}
