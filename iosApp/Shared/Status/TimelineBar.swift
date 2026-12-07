import SwiftUI
import WidgetKit

/// One day's 48 half-hour slots as rounded segments: power on, power off, the past dimmed and the
/// "now" mark on today.
struct TimelineBar: View {
    let off: [Bool]
    /// Minutes since midnight where the "now" mark goes; nil on other days.
    let nowMinute: Int?
    let style: TimelineStyle

    var body: some View {
        GeometryReader { proxy in
            let width = proxy.size.width
            let nowX = nowMinute.map { width * CGFloat($0) / Self.minutesPerDay }

            ZStack(alignment: .leading) {
                segments(width: width)
                    .opacity(nowX == nil ? 1 : Self.pastOpacity)
                    .mask(alignment: .leading) { Rectangle().frame(width: nowX ?? width) }

                if let nowX {
                    segments(width: width)
                        .mask(alignment: .trailing) { Rectangle().frame(width: width - nowX) }

                    RoundedRectangle(cornerRadius: Self.markerRadius)
                        .fill(style.markerColor)
                        .frame(
                            width: Self.markerWidth,
                            height: style.barHeight + Self.markerOverhang
                        )
                        .offset(x: nowX - Self.markerWidth / 2)
                }
            }
        }
        .frame(height: style.barHeight + Self.markerOverhang)
    }

    private static let minutesPerDay: CGFloat = 24 * 60
    private static let pastOpacity = 0.37
    private static let segmentGap: CGFloat = 3
    private static let markerWidth: CGFloat = 3.5
    private static let markerRadius: CGFloat = 2
    private static let markerOverhang: CGFloat = 4

    private func segments(width: CGFloat) -> some View {
        let slotWidth = width / CGFloat(max(off.count, 1))

        return ZStack(alignment: .leading) {
            ForEach(runs, id: \.start) { run in
                Capsule()
                    .fill(run.off ? style.offColor : style.onColor)
                    .frame(width: max(slotWidth * CGFloat(run.length) - Self.segmentGap, 1))
                    .frame(height: style.barHeight)
                    .offset(x: slotWidth * CGFloat(run.start) + Self.segmentGap / 2)
                    .widgetAccentable(run.off && style.offAccentable)
            }
        }
        .frame(width: width, alignment: .leading)
    }

    private var runs: [Run] {
        var runs: [Run] = []

        for (slot, isOff) in off.enumerated() {
            if let last = runs.last, last.off == isOff {
                runs[runs.count - 1].length += 1
            } else {
                runs.append(Run(start: slot, length: 1, off: isOff))
            }
        }

        return runs
    }

    private struct Run {
        let start: Int
        var length: Int
        let off: Bool
    }
}

#Preview("Light") {
    VStack(spacing: 12) {
        TimelineBar(off: .previewToday, nowMinute: 14 * 60 + 26, style: .standard)
        TimelineBar(off: .previewTomorrow, nowMinute: nil, style: .standard)
    }
    .padding()
}

#Preview("Dark") {
    VStack(spacing: 12) {
        TimelineBar(off: .previewToday, nowMinute: 14 * 60 + 26, style: .standard)
        TimelineBar(off: .previewTomorrow, nowMinute: nil, style: .standard)
    }
    .padding()
    .preferredColorScheme(.dark)
}
