#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

extension StatusModel {
    init(_ state: StatusState, languageTag: String) {
        self.init(
            atMs: state.atMs,
            placeId: Int(state.placeId),
            title: Title(state.title),
            updated: state.updated.map(Updated.init),
            configured: state.configured,
            power: PowerState(state.power),
            nextSwitch: state.nextSwitch.map(NextSwitch.init),
            idle: state.idle.map(Idle.init),
            emergency: state.emergency,
            fact: state.fact.map(Fact.init),
            days: state.days.map(DayLine.init),
            timeline: state.timeline.map(TimelineDay.init),
            nowMinute: Int(state.nowMinute),
            upcoming: state.upcoming.map(UpcomingItem.init),
            languageTag: languageTag
        )
    }
}

extension StatusModel.PowerState {
    init(_ power: Power) {
        switch power {
        case Power.on: self = .on
        case Power.off: self = .off
        default: self = .unknown
        }
    }
}

extension StatusModel.Idle {
    init(_ idle: StatusState.Idle) {
        switch idle {
        case StatusState.Idle.setup: self = .setup
        case StatusState.Idle.notPublished: self = .notPublished
        case StatusState.Idle.tapRefresh: self = .tapRefresh
        case StatusState.Idle.noMoreToday: self = .noMoreToday
        case StatusState.Idle.untilEod: self = .untilEndOfDay
        default: self = .noChange
        }
    }
}

extension StatusModel.Day {
    init(_ day: StatusState.Day) {
        self = day == StatusState.Day.today ? .today : .tomorrow
    }
}

extension StatusModel.UpcomingLabel {
    init(_ label: StatusState.UpcomingLabel) {
        switch label {
        case StatusState.UpcomingLabel.now: self = .now
        case StatusState.UpcomingLabel.today: self = .today
        default: self = .tomorrow
        }
    }
}

extension StatusModel.UpcomingNote {
    init(_ note: StatusState.UpcomingNote) {
        switch note {
        case StatusState.UpcomingNote.noMore: self = .noMore
        case StatusState.UpcomingNote.noScheduleYet: self = .noScheduleYet
        default: self = .noOutages
        }
    }
}

extension StatusModel.Title {
    init(_ title: StatusState.Title) {
        self.init(placeName: title.placeName, group: title.group, manyPlaces: title.manyPlaces)
    }
}

extension StatusModel.Updated {
    init(_ updated: StatusState.Updated) {
        self.init(time: updated.time, stale: updated.stale)
    }
}

extension StatusModel.NextSwitch {
    init(_ next: StatusState.NextSwitch) {
        self.init(
            atMs: next.atMs,
            sinceMs: next.sinceMs,
            time: next.time,
            tomorrow: next.tomorrow,
            powerReturns: next.powerReturns
        )
    }
}

extension StatusModel.Fact {
    init(_ fact: StatusState.Fact) {
        self.init(
            known: fact.known,
            on: fact.on,
            elapsedMinutes: Int(fact.elapsedMinutes),
            mismatch: fact.mismatch
        )
    }
}

extension StatusModel.DayLine {
    init(_ line: StatusState.DayLine) {
        self.init(
            day: StatusModel.Day(line.day),
            outages: line.outages,
            powerMinutes: line.powerMinutes.map { Int(truncating: $0) }
        )
    }
}

extension StatusModel.TimelineDay {
    init(_ day: StatusState.TimelineDay) {
        self.init(day: StatusModel.Day(day.day), off: day.off.map { $0.boolValue })
    }
}

extension StatusModel.UpcomingItem {
    init(_ item: StatusState.UpcomingItem) {
        self.init(
            label: StatusModel.UpcomingLabel(item.label),
            time: item.time,
            note: item.note.map(StatusModel.UpcomingNote.init),
            durationMinutes: item.durationMinutes.map { Int(truncating: $0) }
        )
    }
}
