import SwiftUI

/// Equal-width segments. The control is a system one, so it adopts Liquid Glass on iOS 26 by
/// itself.
struct SegmentedPickerView: View {
    let labels: [String]
    let selectedIndex: Int
    let onSelect: (Int) -> Void

    @State private var shown: Int

    init(labels: [String], selectedIndex: Int, onSelect: @escaping (Int) -> Void) {
        self.labels = labels
        self.selectedIndex = selectedIndex
        self.onSelect = onSelect
        _shown = State(initialValue: selectedIndex)
    }

    var body: some View {
        Picker("", selection: selection) {
            ForEach(labels.indices, id: \.self) { index in
                Text(labels[index]).tag(index)
            }
        }
        .pickerStyle(.segmented)
        .onChange(of: selectedIndex) { _, index in shown = index }
    }

    private var selection: Binding<Int> {
        Binding(
            get: { shown },
            set: { index in
                shown = index
                onSelect(index)
            }
        )
    }
}

#Preview("Languages light") {
    SegmentedPickerView(
        labels: ["System", "Українська", "English"],
        selectedIndex: 1,
        onSelect: { _ in }
    )
    .padding()
}

#Preview("Minutes dark") {
    SegmentedPickerView(
        labels: ["5", "10", "15", "30", "60"],
        selectedIndex: 2,
        onSelect: { _ in }
    )
    .padding()
    .preferredColorScheme(.dark)
}
