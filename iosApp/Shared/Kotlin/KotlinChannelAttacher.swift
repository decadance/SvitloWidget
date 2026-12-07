#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif

/// Attaches the channel through `:shared`, then tells the widgets and words what was found.
struct KotlinChannelAttacher: ChannelAttaching {
    let l10n: L10n

    @MainActor
    func attach(name: String, placeId: Int) async -> [String] {
        let attached: ChannelState?

        do {
            attached = try await AppGroup.shared.channelAttacher.attach(
                name: name,
                placeId: Int32(placeId)
            )
        } catch {
            return [l10n.text("share_failed", error.localizedDescription)]
        }

        SyncCoordinator.reloadWidgets()

        let place = AppGroup.shared.prefs.place(id: Int32(placeId))

        guard let state = attached, let place else { return [] }

        let section = ChannelSectionState.companion.create(
            place: place,
            state: state,
            checking: false,
            regions: AppGroup.shared.feedStorage.load()?.regions ?? [],
            today: ScheduleCalculator.shared.now().date
        )

        return l10n.lines(section.status)
    }
}
