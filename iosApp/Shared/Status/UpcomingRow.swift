import SwiftUI

/// One outage: a dot, the day, the time range and how long it lasts; a note keeps the columns.
struct UpcomingRow: View {
    let row: UpcomingRowText
    var compact = false

    var body: some View {
        HStack(spacing: 10) {
            Circle()
                .fill(PowerPalette.off.bar)
                .frame(width: 8, height: 8)
                .opacity(row.isOutage ? 1 : 0)

            Text(row.day)
                .foregroundStyle(.secondary)
                .minimumScaleFactor(Self.dayScale)
                .frame(width: Self.dayWidth, alignment: .leading)

            Text(row.time)
                .fontWeight(row.isOutage ? .semibold : .regular)
                .foregroundStyle(row.isOutage ? .primary : .secondary)
                .fixedSize(horizontal: true, vertical: false)

            Spacer(minLength: 0)

            Text(row.duration.isEmpty ? " " : row.duration)
                .foregroundStyle(.secondary)
        }
        .font(compact ? .footnote : .subheadline)
        .lineLimit(1)
    }

    private static let dayWidth: CGFloat = 72
    private static let dayScale: CGFloat = 0.8
}

#Preview("Light") {
    VStack(spacing: 8) {
        UpcomingRow(row: .previewOutage)
        UpcomingRow(row: .previewNote)
    }
    .padding()
}

#Preview("Dark") {
    VStack(spacing: 8) {
        UpcomingRow(row: .previewOutage)
        UpcomingRow(row: .previewNote)
    }
    .padding()
    .preferredColorScheme(.dark)
}
