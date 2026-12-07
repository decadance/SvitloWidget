import SvitlografCore
import WidgetKit

/// One entry for every moment the widget's look changes, from the App Group's saved data.
struct StatusProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> StatusEntry {
        StatusEntry(.previewOn, look: Self.defaultLook(of: context))
    }

    /// The real status. In the gallery, with nothing set up, a sample shows what the widget does.
    func snapshot(for configuration: SelectPlaceIntent, in context: Context) async -> StatusEntry {
        let state = AppleStatus.shared.current(placeId: placeId(configuration), nowMs: nowMs)
        let model = model(state)
        let shown = context.isPreview && !model.configured
            ? StatusModel.demo(languageTag: AppGroup.shared.languageTag)
            : model

        return StatusEntry(shown, look: look(configuration, context))
    }

    func timeline(
        for configuration: SelectPlaceIntent,
        in context: Context
    ) async -> Timeline<StatusEntry> {
        let states = AppleStatus.shared.timeline(placeId: placeId(configuration), nowMs: nowMs)
        let look = look(configuration, context)
        let entries = states.map { StatusEntry(model($0), look: look) }
        let last = entries.last?.date ?? .now

        return Timeline(entries: entries, policy: .after(last.addingTimeInterval(Self.reloadDelay)))
    }

    private static let reloadDelay: TimeInterval = 15 * 60

    private var nowMs: Int64 { Date.now.milliseconds }

    /// What the app shows at the family's size: a placeholder isn't configured.
    private static func defaultLook(of context: Context) -> LookKind {
        guard let family = LookFamily(context.family) else { return .classic }

        return LookKind(AppleLooks.shared.resolve(family: family.kotlin, own: nil))
    }

    /// Zero asks for the selected address.
    private func placeId(_ configuration: SelectPlaceIntent) -> Int32 {
        Int32(configuration.place?.id ?? 0)
    }

    /// The widget's own look at its family's size, else the app's.
    private func look(_ configuration: SelectPlaceIntent, _ context: Context) -> LookKind {
        guard let family = LookFamily(context.family) else { return .classic }

        let own = configuration.look(for: family)?.kotlin

        return LookKind(AppleLooks.shared.resolve(family: family.kotlin, own: own))
    }

    private func model(_ state: StatusState) -> StatusModel {
        StatusModel(state, languageTag: AppGroup.shared.languageTag)
    }
}
