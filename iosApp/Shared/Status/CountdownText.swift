import SwiftUI

/// "Off at 14:00 · in 50:00": the label, then a live countdown to the next switch. Without a
/// label, just the countdown.
struct CountdownText: View {
    let label: String
    let from: Date
    let until: Date

    var body: some View {
        if until <= from {
            Text(label)
        } else if label.isEmpty {
            timer
        } else {
            Text(label) + timer
        }
    }

    private var timer: Text {
        Text(timerInterval: from...until, countsDown: true)
            .fontWeight(.bold)
            .monospacedDigit()
    }
}

#Preview("Light") {
    CountdownText(
        label: "Off at 14:00 · in ",
        from: .now,
        until: .now.addingTimeInterval(50 * 60)
    )
    .padding()
}

#Preview("Dark, long") {
    CountdownText(
        label: "Вимкнуть завтра о 06:00 · через ",
        from: .now,
        until: .now.addingTimeInterval(17 * 3600 + 25 * 60)
    )
    .padding()
    .preferredColorScheme(.dark)
}
