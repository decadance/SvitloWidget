import WidgetKit

/// The status at the moment [date], and the look to draw it in; the address's id is in the
/// model.
struct StatusEntry: TimelineEntry {
    let date: Date
    let model: StatusModel
    let look: LookKind

    init(_ model: StatusModel, look: LookKind) {
        date = model.date
        self.model = model
        self.look = look
    }
}
