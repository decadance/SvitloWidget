import SwiftUI

/// Wrapping single-choice chips; tapping the selected one again clears the choice.
struct ChoiceChipsView: View {
    let options: [String]
    let selected: String?
    let onSelect: (String?) -> Void

    var body: some View {
        container
    }

    @ViewBuilder private var container: some View {
        if #available(iOS 26, *), !GlassSupport.forcesFallback {
            GlassEffectContainer(spacing: 8) { chips }
        } else {
            chips
        }
    }

    private var chips: some View {
        FlowLayout(spacing: 8) {
            ForEach(options, id: \.self) { option in
                chip(option)
            }
        }
    }

    private func chip(_ option: String) -> some View {
        let isSelected = option == selected

        return Button {
            onSelect(isSelected ? nil : option)
        } label: {
            if isSelected {
                Label(option, systemImage: "checkmark")
            } else {
                Text(option).frame(minWidth: 24)
            }
        }
        .buttonRole(isSelected ? .filled : .tonal)
        .buttonBorderShape(.capsule)
    }
}

private let groups = (1...6).flatMap { queue in ["\(queue).1", "\(queue).2"] }

#Preview("Selected light") {
    ChoiceChipsView(options: groups, selected: "2.1", onSelect: { _ in }).padding()
}

#Preview("None dark") {
    ChoiceChipsView(options: groups, selected: nil, onSelect: { _ in }).padding()
        .preferredColorScheme(.dark)
}
