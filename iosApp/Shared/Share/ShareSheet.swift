import SwiftUI

/// The native share sheet: the channel, an address to attach it to, and the result.
struct ShareSheet: View {
    let state: ShareModel.State
    let places: [PlaceOption]
    @Binding var selectedId: Int
    let l10n: L10n
    let onAttach: () -> Void
    let onClose: () -> Void

    var body: some View {
        NavigationStack {
            Form {
                content
            }
            .navigationTitle(l10n.text("share_title"))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(l10n.text("share_cancel"), action: onClose)
                }

                ToolbarItem(placement: .confirmationAction) {
                    ShareActionButton(state: state, l10n: l10n, onAttach: onAttach, onDone: onClose)
                }
            }
        }
    }

    @ViewBuilder
    private var content: some View {
        switch state {
        case .loading:
            EmptyView()
        case .noLink:
            Section { Text(l10n.text("share_no_link")) }
        case .ready(let channel):
            channelSections(channel)
        case .attaching(let channel):
            channelSections(channel)
                .disabled(true)

            Section {
                HStack(spacing: 10) {
                    ProgressView()

                    Text(l10n.text("share_checking"))
                }
            }
        case .result(let channel, let lines):
            channelSections(channel)
                .disabled(true)

            Section {
                ForEach(lines, id: \.self) { line in Text(line) }
            }
        }
    }

    @ViewBuilder
    private func channelSections(_ channel: String) -> some View {
        Section {
            LabeledContent(l10n.text("share_channel"), value: "t.me/\(channel)")
        }

        if places.count > 1 {
            Section {
                Picker(l10n.text("share_address"), selection: $selectedId) {
                    ForEach(places) { place in
                        Text(place.name).tag(place.id)
                    }
                }
            }
        }
    }
}

#Preview("Ready, two addresses") {
    ShareSheet(
        state: .ready(channel: "svitlobot_DesantniyBylv"),
        places: .previewTwo,
        selectedId: .constant(1),
        l10n: .previewEnglish,
        onAttach: {},
        onClose: {}
    )
}

#Preview("Ready, one address, dark") {
    ShareSheet(
        state: .ready(channel: "svitlobot_DesantniyBylv"),
        places: .previewOne,
        selectedId: .constant(1),
        l10n: .previewUkrainian,
        onAttach: {},
        onClose: {}
    )
    .preferredColorScheme(.dark)
}

#Preview("Attaching") {
    ShareSheet(
        state: .attaching(channel: "svitlobot_DesantniyBylv"),
        places: .previewTwo,
        selectedId: .constant(1),
        l10n: .previewEnglish,
        onAttach: {},
        onClose: {}
    )
}

#Preview("Result") {
    ShareSheet(
        state: .result(channel: "svitlobot_DesantniyBylv", lines: .previewResult),
        places: .previewTwo,
        selectedId: .constant(2),
        l10n: .previewEnglish,
        onAttach: {},
        onClose: {}
    )
}

#Preview("No link, dark") {
    ShareSheet(
        state: .noLink,
        places: .previewOne,
        selectedId: .constant(1),
        l10n: .previewUkrainian,
        onAttach: {},
        onClose: {}
    )
    .preferredColorScheme(.dark)
}
