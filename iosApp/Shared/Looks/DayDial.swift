import SwiftUI
import WidgetKit

/// A day as a ring starting at 12 o'clock: a stroke per on and off run, and the "now" mark.
struct DayDial: View {
    let off: [Bool]
    /// Minutes since midnight where the "now" mark goes; nil on other days.
    let nowMinute: Int?
    let style: TimelineStyle
    let lineWidth: CGFloat

    var body: some View {
        ZStack {
            ForEach(runs, id: \.start) { run in
                Circle()
                    .trim(from: run.from, to: run.to)
                    .stroke(
                        run.off ? style.offColor : style.onColor,
                        style: StrokeStyle(lineWidth: lineWidth, lineCap: .butt)
                    )
                    .widgetAccentable(run.off && style.offAccentable)
            }

            if let nowMinute {
                marker(minute: nowMinute)
            }
        }
        .padding(lineWidth / 2)
        .rotationEffect(.degrees(-90))
    }

    private static let minutesPerDay = 24.0 * 60
    private static let runGap = 0.006

    private func marker(minute: Int) -> some View {
        GeometryReader { proxy in
            let radius = min(proxy.size.width, proxy.size.height) / 2
            let angle = Double(minute) / Self.minutesPerDay * 2 * .pi
            let diameter = lineWidth + Self.markerOverhang

            Circle()
                .fill(style.markerColor)
                .frame(width: diameter, height: diameter)
                .position(
                    x: proxy.size.width / 2 + radius * CGFloat(cos(angle)),
                    y: proxy.size.height / 2 + radius * CGFloat(sin(angle))
                )
        }
    }

    private static let markerOverhang: CGFloat = 4

    private var runs: [Run] {
        var runs: [Run] = []

        for (slot, isOff) in off.enumerated() {
            if let last = runs.last, last.off == isOff {
                runs[runs.count - 1].length += 1
            } else {
                runs.append(Run(start: slot, length: 1, off: isOff, slots: off.count))
            }
        }

        return runs
    }

    private struct Run {
        let start: Int
        var length: Int
        let off: Bool
        let slots: Int

        /// A run is a little shorter at both ends, so neighbours don't touch.
        var from: CGFloat { CGFloat(start) / CGFloat(slots) + gap }
        var to: CGFloat { CGFloat(start + length) / CGFloat(slots) - gap }

        private var gap: CGFloat { length == slots ? 0 : CGFloat(DayDial.runGap) / 2 }
    }
}

#Preview("Light") {
    DayDial(off: .previewToday, nowMinute: 14 * 60 + 26, style: .standard, lineWidth: 12)
        .frame(width: 120, height: 120)
        .padding()
}

#Preview("Dark, all on") {
    DayDial(off: [Bool](repeating: false, count: 48), nowMinute: 600, style: .standard, lineWidth: 10)
        .frame(width: 100, height: 100)
        .padding()
        .preferredColorScheme(.dark)
}
