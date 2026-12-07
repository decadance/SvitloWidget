import SwiftUI

/// A horizontal row of capsule buttons, one per place, and an optional "add" button.
struct PlaceSelectorView: View {
    let labels: [String]
    let ids: [Int]
    let selectedId: Int
    let addLabel: String?
    let onSelect: (Int) -> Void
    let onAdd: () -> Void

    /// The glass shadow is drawn outside the chips; the island has to leave room for it.
    private static let sideRoom: CGFloat = 12
    private static let verticalRoom: CGFloat = 10

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            container
                .padding(.horizontal, Self.sideRoom)
                .padding(.vertical, Self.verticalRoom)
        }
        .scrollClipDisabled()
        .padding(.horizontal, -Self.sideRoom)
    }

    @ViewBuilder private var container: some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            GlassEffectContainer(spacing: 8) { chips }
        } else {
            chips
        }
    }

    private var chips: some View {
        HStack(spacing: 8) {
            ForEach(ids.indices, id: \.self) { index in
                chip(index)
            }

            if let addLabel {
                Button {
                    resignFocus()
                    onAdd()
                } label: {
                    Label(addLabel, systemImage: "plus")
                }
                .buttonRole(.tonal)
                .buttonBorderShape(.capsule)
            }
        }
        .padding(.vertical, 4)
    }

    private func chip(_ index: Int) -> some View {
        let selected = ids[index] == selectedId

        return Button {
            guard !selected else { return }

            resignFocus()
            onSelect(ids[index])
        } label: {
            if selected {
                Label(labels[index], systemImage: "checkmark")
            } else {
                Text(labels[index])
            }
        }
        .buttonRole(selected ? .filled : .tonal)
        .buttonBorderShape(.capsule)
    }
}

#Preview("Places light") {
    PlaceSelectorView(
        labels: ["Дім", "Робота", "Address 3"],
        ids: [1, 2, 3],
        selectedId: 2,
        addLabel: "Add address",
        onSelect: { _ in },
        onAdd: {}
    )
    .padding()
}

#Preview("Full dark") {
    PlaceSelectorView(
        labels: ["Дім", "Робота", "Дача", "Мама", "Address 5"],
        ids: [1, 2, 3, 4, 5],
        selectedId: 1,
        addLabel: nil,
        onSelect: { _ in },
        onAdd: {}
    )
    .padding()
    .preferredColorScheme(.dark)
}
