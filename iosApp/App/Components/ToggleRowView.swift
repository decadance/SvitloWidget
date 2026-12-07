import SwiftUI

/// A title and subtitle with a switch. The switch is a system control, so it adopts Liquid Glass
/// on iOS 26 by itself.
struct ToggleRowView: View {
    let title: String
    let subtitle: String
    let isOn: Bool
    let onChange: (Bool) -> Void

    @State private var shown: Bool

    init(title: String, subtitle: String, isOn: Bool, onChange: @escaping (Bool) -> Void) {
        self.title = title
        self.subtitle = subtitle
        self.isOn = isOn
        self.onChange = onChange
        _shown = State(initialValue: isOn)
    }

    var body: some View {
        Toggle(isOn: binding) {
            VStack(alignment: .leading, spacing: 2) {
                Text(title).font(.headline)
                Text(subtitle).font(.subheadline).foregroundStyle(.secondary)
            }
        }
        .tint(.accentColor)
        .onChange(of: isOn) { _, value in shown = value }
    }

    private var binding: Binding<Bool> {
        Binding(
            get: { shown },
            set: { value in
                shown = value
                onChange(value)
            }
        )
    }
}

#Preview("On light") {
    ToggleRowView(
        title: "Schedule changes",
        subtitle: "Tell me when the schedule of an address changes",
        isOn: true,
        onChange: { _ in }
    )
    .padding()
}

#Preview("Off dark") {
    ToggleRowView(
        title: "Before an outage",
        subtitle: "Remind me 15 minutes before power goes off",
        isOn: false,
        onChange: { _ in }
    )
    .padding()
    .preferredColorScheme(.dark)
}
