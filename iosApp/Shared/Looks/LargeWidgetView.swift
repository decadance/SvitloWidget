import SwiftUI
import WidgetKit

/// The medium layout with bigger bars and the list of upcoming outages that fits; with
/// [bigCountdown] a big countdown stands in for the pill.
struct LargeWidgetView: View {
    let model: StatusModel
    let l10n: L10n
    let style: TimelineStyle
    var bigCountdown = false

    var body: some View {
        ViewThatFits(in: .vertical) {
            column(upcomingRows: StatusModel.maxUpcoming)
            column(upcomingRows: 5)
            column(upcomingRows: 3)
            column(upcomingRows: 2)
        }
    }

    private var bigCountdownBlock: some View {
        let texts = LookTexts(model, l10n: l10n)

        return VStack(alignment: .leading, spacing: 0) {
            Text(texts.label)
                .font(.subheadline)
                .foregroundStyle(.secondary)
                .lineLimit(1)

            LookCountdown(
                model: model,
                idle: texts.time,
                font: .system(size: 44, weight: .semibold),
                alignment: .leading
            )
        }
        .widgetAccentable()
    }

    private func column(upcomingRows: Int) -> some View {
        let texts = StatusTexts(model, l10n: l10n)

        return VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 4) {
                    PowerStatusLine(
                        model: model,
                        l10n: l10n,
                        badgeDiameter: 48,
                        statusFont: .title2
                    )
                    .widgetAccentable()

                    StatusHeader(model: model, l10n: l10n, font: .footnote)
                }

                Spacer(minLength: 0)

                WidgetRefreshButton(label: l10n.text("refresh"), diameter: 34)
            }

            if bigCountdown {
                bigCountdownBlock
            } else {
                CountdownPill(model: model, l10n: l10n, fillsWidth: true)
                    .widgetAccentable()
            }

            if model.configured {
                TimelineBars(
                    days: model.timeline,
                    nowMinute: model.nowMinute,
                    l10n: l10n,
                    style: style.with(barHeight: 16, showHourScale: true)
                )

                DayLinesView(model: model, l10n: l10n)
            }

            if let emergency = texts.emergencyBanner {
                Text(emergency)
                    .font(.footnote)
                    .foregroundStyle(PowerPalette.factMismatch)
                    .lineLimit(2)
            }

            if model.configured, !model.upcoming.isEmpty {
                UpcomingList(model: model, l10n: l10n, limit: upcomingRows, compact: true)
            }

            Spacer(minLength: 0)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview("On") {
    LargeWidgetView(model: .previewOn, l10n: .previewEnglish, style: .standard)
        .frame(width: 332, height: 350)
        .padding()
}

#Preview("Off, channel disagrees, dark") {
    LargeWidgetView(model: .previewOffMismatch, l10n: .previewUkrainian, style: .standard)
        .frame(width: 332, height: 350)
        .padding()
        .preferredColorScheme(.dark)
}

#Preview("Big countdown") {
    LargeWidgetView(
        model: .previewOn,
        l10n: .previewEnglish,
        style: .standard,
        bigCountdown: true
    )
    .frame(width: 332, height: 350)
    .padding()
}

#Preview("Set up") {
    LargeWidgetView(model: .previewUnconfigured, l10n: .previewEnglish, style: .standard)
        .frame(width: 332, height: 350)
        .padding()
}
