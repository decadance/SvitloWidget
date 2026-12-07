import Foundation

/// Every text the looks show, finished and in the app's language: the Swift twin of the Android
/// widget's `LookTexts`. Without a next switch (not set up, no schedule, nothing more to come)
/// the idle text fills `label`, `twoLine` and `until`, `untilWord` is empty and `time` is "—";
/// the look then has no countdown.
struct LookTexts {
    /// "Power is on", or "Set up the widget".
    let status: String
    /// "Off at 14:00", "Off tomorrow at 14:00".
    let label: String
    /// "until" or "until tmrw", over `time`.
    let untilWord: String
    /// "Off at\n14:00" on two lines.
    let twoLine: String
    /// "until 14:00" or "until 14:00 tmrw".
    let until: String
    /// The switch time, "24:00" at midnight; "—" when there is none.
    let time: String
    /// The address and when the schedule was fetched.
    let subtitle: String
    /// Today's outage hours, "Today: 14:00–18:00"; nil without today's schedule.
    let intervals: String?
    let today: String
    let tomorrow: String

    init(_ model: StatusModel, l10n: L10n) {
        let texts = StatusTexts(model, l10n: l10n)
        let next = model.configured && model.power != .unknown ? model.nextSwitch : nil
        let idle = Self.idleText(model, l10n: l10n)

        status = texts.statusText
        label = next == nil ? idle : texts.nextChangeLine ?? idle
        subtitle = texts.subtitle
        intervals = model.days.first { $0.day == .today }.map {
            l10n.text("intervals_today", $0.outages ?? l10n.text("no_outages"))
        }
        today = l10n.text("today")
        tomorrow = l10n.text("tomorrow")

        if let next {
            let power = model.power
            untilWord = l10n.text(next.tomorrow ? "c_until_word_tomorrow" : "c_until_word")
            twoLine = l10n.text(power == .on ? "c_off_two" : "c_on_two", next.time)
            until = l10n.text(next.tomorrow ? "c_until_tomorrow" : "c_until", next.time)
            time = next.time
        } else {
            untilWord = ""
            twoLine = idle
            until = idle
            time = Self.idleTime
        }
    }

    static let idleTime = "—"

    /// Upstream's three idle texts: the classic widget's others point at a refresh button or a
    /// long explanation that these looks have no room for.
    private static func idleText(_ model: StatusModel, l10n: L10n) -> String {
        if !model.configured { return l10n.text("setup_hint") }
        if model.power == .unknown { return l10n.text("not_published") }

        return l10n.text("no_change")
    }
}
