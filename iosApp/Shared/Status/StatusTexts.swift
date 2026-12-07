import Foundation

/// The words of the status views: the Swift twin of the Android widget's `WidgetTexts`.
struct StatusTexts {
    let model: StatusModel
    let l10n: L10n

    init(_ model: StatusModel, l10n: L10n) {
        self.model = model
        self.l10n = l10n
    }

    /// The address and group, or the app's name until one is set up.
    var title: String {
        let place = l10n.placeName(model.title.placeName, id: model.placeId)

        switch (model.title.manyPlaces, model.title.group) {
        case (true, let group?): return l10n.text("place_group_fmt", place, group)
        case (true, nil): return place
        case (false, let group?): return l10n.text("group_fmt", group)
        case (false, nil): return l10n.text("app_name")
        }
    }

    /// The title, then when the data was fetched; a stale fetch gets a warning mark.
    var subtitle: String {
        guard let updated = model.updated else { return title }

        return l10n.text(updated.stale ? "updated_stale_fmt" : "updated_fmt", title, updated.time)
    }

    var statusText: String {
        guard model.configured else { return l10n.text("power_setup") }

        switch model.power {
        case .on: return l10n.text("power_on")
        case .off: return l10n.text("power_off")
        case .unknown: return l10n.text("power_unknown")
        }
    }

    /// "Back at 14:30 · in ", or "until 14:30 · " when [short]; the countdown follows it.
    func countdownLabel(short: Bool) -> String? {
        guard let next = model.nextSwitch else { return nil }

        let key: String
        if short {
            key = next.tomorrow ? "next_until_tomorrow" : "next_until"
        } else if model.power == .on {
            key = next.tomorrow ? "next_off_tomorrow" : "next_off"
        } else {
            key = next.tomorrow ? "next_on_tomorrow" : "next_on"
        }

        return l10n.text(key, next.time)
    }

    /// The next switch as a plain line, for views without the countdown.
    var nextChangeLine: String? {
        guard let next = model.nextSwitch else { return nil }

        let key: String
        if model.power == .on {
            key = next.tomorrow ? "next_off_at_tomorrow" : "next_off_at"
        } else {
            key = next.tomorrow ? "next_on_at_tomorrow" : "next_on_at"
        }

        return l10n.text(key, next.time)
    }

    /// What to say when no switch time is known.
    var idleText: String? {
        guard let idle = model.idle else { return nil }

        switch idle {
        case .setup: return l10n.text("setup_hint")
        case .notPublished: return l10n.text("not_published")
        case .tapRefresh: return l10n.text("tap_refresh")
        case .noMoreToday: return l10n.text("no_more_today")
        case .untilEndOfDay: return l10n.text("until_eod")
        case .noChange: return l10n.text("no_change")
        }
    }

    var emergencyBanner: String? {
        model.emergency ? l10n.text("emergency_banner") : nil
    }

    /// "· actual: on 2 h", "⚠ · actual: off 30 min" or "· actual: ?"; nil without a channel.
    var factText: String? {
        guard let fact = model.fact else { return nil }
        guard fact.known else { return l10n.text("fact_unknown") }

        let elapsed = l10n.duration(minutes: fact.elapsedMinutes)
        let text = l10n.text(fact.on ? "fact_on" : "fact_off", elapsed)

        return fact.mismatch ? Self.mismatchMark + text : text
    }

    /// "Today: 03:30–10:30 · power 13 h"; a day without outages has no total.
    func dayLineText(_ line: StatusModel.DayLine) -> String {
        let key = line.day == .today ? "intervals_today" : "intervals_tomorrow"
        let label = l10n.text(key, outages(of: line))

        guard let powerMinutes = line.powerMinutes else { return label }

        return l10n.text("with_power_total", label, l10n.duration(minutes: powerMinutes))
    }

    func dayLabel(_ day: StatusModel.Day) -> String {
        l10n.text(day == .today ? "today" : "tomorrow")
    }

    func upcomingRow(_ item: StatusModel.UpcomingItem) -> UpcomingRowText {
        UpcomingRowText(
            day: upcomingLabel(item.label),
            time: item.time ?? item.note.map(noteText) ?? "",
            duration: item.durationMinutes.map(l10n.duration(minutes:)) ?? "",
            isOutage: item.note == nil
        )
    }

    private static let mismatchMark = "⚠ "

    private func outages(of line: StatusModel.DayLine) -> String {
        line.outages ?? l10n.text("no_outages")
    }

    private func upcomingLabel(_ label: StatusModel.UpcomingLabel) -> String {
        switch label {
        case .now: return l10n.text("now_label")
        case .today: return l10n.text("today")
        case .tomorrow: return l10n.text("tomorrow")
        }
    }

    private func noteText(_ note: StatusModel.UpcomingNote) -> String {
        switch note {
        case .noMore: return l10n.text("row_no_more")
        case .noScheduleYet: return l10n.text("no_schedule_yet")
        case .noOutages: return l10n.text("no_outages")
        }
    }
}

/// One row of the upcoming outages list: an outage, or a note about a day.
struct UpcomingRowText: Equatable {
    let day: String
    let time: String
    let duration: String
    let isOutage: Bool
}
