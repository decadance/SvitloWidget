import SwiftUI

/// Lays views out left to right, centred on each line, and wraps onto a new line when the next
/// one does not fit.
struct FlowLayout: Layout {
    var spacing: CGFloat = 8

    /// Takes the whole proposed width, so the lines are laid out against it when placed.
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.width ?? .infinity
        let size = arrange(width: width, subviews: subviews).size

        return CGSize(width: width.isFinite ? width : size.width, height: size.height)
    }

    func placeSubviews(
        in bounds: CGRect,
        proposal: ProposedViewSize,
        subviews: Subviews,
        cache: inout ()
    ) {
        let arrangement = arrange(width: bounds.width, subviews: subviews)

        for (index, origin) in arrangement.origins.enumerated() {
            subviews[index].place(
                at: CGPoint(x: bounds.minX + origin.x, y: bounds.minY + origin.y),
                proposal: .unspecified
            )
        }
    }

    private func arrange(width: CGFloat, subviews: Subviews) -> (size: CGSize, origins: [CGPoint]) {
        let sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        let lines = split(sizes, width: width)
        var origins: [CGPoint] = []
        var y: CGFloat = 0
        var widest: CGFloat = 0

        for line in lines {
            let lineHeight = line.map { sizes[$0].height }.max() ?? 0
            var x: CGFloat = 0

            for index in line {
                origins.append(CGPoint(x: x, y: y + (lineHeight - sizes[index].height) / 2))
                x += sizes[index].width + spacing
            }

            widest = max(widest, x - spacing)
            y += lineHeight + spacing
        }

        return (CGSize(width: widest, height: max(y - spacing, 0)), origins)
    }

    /// The indices of the views on each line.
    private func split(_ sizes: [CGSize], width: CGFloat) -> [[Int]] {
        var lines: [[Int]] = []
        var lineWidth: CGFloat = 0

        for (index, size) in sizes.enumerated() {
            let fits = lineWidth + size.width <= width

            if lines.isEmpty || !fits {
                lines.append([index])
                lineWidth = size.width + spacing
            } else {
                lines[lines.count - 1].append(index)
                lineWidth += size.width + spacing
            }
        }

        return lines
    }
}
