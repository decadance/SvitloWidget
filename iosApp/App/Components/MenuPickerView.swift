import SwiftUI

/// A labelled menu of options. The menu is a system control, so it adopts Liquid Glass on iOS 26
/// by itself; its value stays on one line (shrinking if needed), so the row's height is the same
/// whatever the language.
struct MenuPickerView: View {
    let label: String
    let valueText: String
    let options: [String]
    let selectedIndex: Int
    let enabled: Bool
    let onSelect: (Int) -> Void

    var body: some View {
        LabeledContent(label) {
            if enabled {
                Menu {
                    Picker(label, selection: selection) {
                        ForEach(options.indices, id: \.self) { index in
                            Text(options[index]).tag(index)
                        }
                    }
                } label: {
                    HStack(spacing: 4) {
                        Text(valueText)
                            .lineLimit(1)
                            .minimumScaleFactor(0.7)
                        Image(systemName: "chevron.up.chevron.down")
                            .font(.footnote)
                    }
                }
            } else {
                Text(valueText).foregroundStyle(.secondary)
            }
        }
    }

    private var selection: Binding<Int> {
        Binding(get: { selectedIndex }, set: onSelect)
    }
}

#Preview("Region light") {
    MenuPickerView(
        label: "Region",
        valueText: "Odesa Region",
        options: ["Kyiv Region", "Lviv Region", "Odesa Region"],
        selectedIndex: 2,
        enabled: true,
        onSelect: { _ in }
    )
    .padding()
}

#Preview("No data dark") {
    MenuPickerView(
        label: "Region",
        valueText: "No data yet",
        options: [],
        selectedIndex: -1,
        enabled: false,
        onSelect: { _ in }
    )
    .padding()
    .preferredColorScheme(.dark)
}
