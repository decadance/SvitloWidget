import SwiftUI

/// One button of a row: the Swift twin of the Compose `ButtonItem`.
struct ButtonRowItem: Identifiable {
    let id: Int
    let label: String
    let role: IslandButtonRole
    let symbol: String?
    let enabled: Bool
    let action: () -> Void
}

enum ButtonRowArrangement {
    case flow, halves, fill, stack
}

/// The view behind every button-row island. System buttons adopt Liquid Glass on iOS 26 by
/// themselves. A `GlassEffectContainer` is left out on purpose: it made the flow layout wrap as if
/// the row were only as wide as its first button.
struct ButtonRowView: View {
    let items: [ButtonRowItem]
    let arrangement: ButtonRowArrangement

    var body: some View {
        content
    }

    @ViewBuilder private var content: some View {
        switch arrangement {
        case .flow:
            FlowLayout(spacing: 8) {
                ForEach(items) { item in button(item) }
            }
        case .halves:
            halves
        case .fill:
            VStack {
                ForEach(items) { item in button(item, fillsWidth: true) }
            }
            .controlSize(.large)
        case .stack:
            VStack(alignment: .leading, spacing: 8) {
                ForEach(items) { item in button(item) }
            }
        }
    }

    private var halves: some View {
        HStack(spacing: 12) {
            ForEach(items.prefix(2)) { item in
                button(item, fillsWidth: true)
            }

            if items.count < 2 {
                Color.clear.frame(maxWidth: .infinity, maxHeight: 0)
            }
        }
        .controlSize(.large)
    }

    /// The width goes on the label: a glass button hugs its label, not the frame around it.
    private func button(_ item: ButtonRowItem, fillsWidth: Bool = false) -> some View {
        Button(role: item.role == .destructive ? .destructive : nil) {
            resignFocus()
            item.action()
        } label: {
            Group {
                if let symbol = item.symbol {
                    Label(item.label, systemImage: symbol)
                } else {
                    Text(item.label)
                }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.8)
            .frame(maxWidth: fillsWidth ? .infinity : nil)
        }
        .buttonRole(item.role)
        .disabled(!item.enabled)
    }
}

private enum ButtonRowPreviews {
    static let channel = [
        item(0, "Pick on map", .tonal),
        item(1, "Check", .text),
        item(2, "Remove", .destructive),
    ]
    static let place = [
        item(0, "Add widget", .tonal, symbol: "plus"),
        item(1, "Delete place", .destructive),
    ]
    static let refresh = [item(0, "Refresh now", .filled, symbol: "arrow.clockwise")]
    static let permissions = [item(0, "Allow notifications", .attention)]

    private static func item(
        _ id: Int,
        _ label: String,
        _ role: IslandButtonRole,
        symbol: String? = nil
    ) -> ButtonRowItem {
        ButtonRowItem(id: id, label: label, role: role, symbol: symbol, enabled: true, action: {})
    }
}

#Preview("Flow light") {
    ButtonRowView(items: ButtonRowPreviews.channel, arrangement: .flow).padding()
}

#Preview("Flow dark") {
    ButtonRowView(items: ButtonRowPreviews.channel, arrangement: .flow).padding()
        .preferredColorScheme(.dark)
}

#Preview("Halves light") {
    ButtonRowView(items: ButtonRowPreviews.place, arrangement: .halves).padding()
}

#Preview("Halves dark") {
    ButtonRowView(items: ButtonRowPreviews.place, arrangement: .halves).padding()
        .preferredColorScheme(.dark)
}

#Preview("Fill light") {
    ButtonRowView(items: ButtonRowPreviews.refresh, arrangement: .fill).padding()
}

#Preview("Fill dark") {
    ButtonRowView(items: ButtonRowPreviews.refresh, arrangement: .fill).padding()
        .preferredColorScheme(.dark)
}

#Preview("Stack light") {
    ButtonRowView(items: ButtonRowPreviews.permissions, arrangement: .stack).padding()
}

#Preview("Stack dark") {
    ButtonRowView(items: ButtonRowPreviews.permissions, arrangement: .stack).padding()
        .preferredColorScheme(.dark)
}
