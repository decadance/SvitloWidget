#if SVITLOGRAF_UI
import SvitlografUi
#else
import SvitlografCore
#endif
import Foundation

/// The Share extension's state: the channel in the shared text, the address to attach it to, and
/// what the attach found.
@MainActor
final class ShareModel: ObservableObject {
    enum State: Equatable {
        case loading
        case noLink
        case ready(channel: String)
        case attaching(channel: String)
        case result(channel: String, lines: [String])
    }

    let places: [PlaceOption]
    @Published var selectedId: Int
    @Published private(set) var state: State = .loading

    private let attacher: ChannelAttaching

    init(places: [PlaceOption], selectedId: Int, attacher: ChannelAttaching) {
        self.places = places
        self.selectedId = selectedId
        self.attacher = attacher
    }

    /// The addresses to choose from: with one, there is nothing to choose.
    var showsPicker: Bool { places.count > 1 }

    func load(text: String) {
        guard let channel = ChannelLink.shared.find(text: text) else {
            state = .noLink
            return
        }

        state = .ready(channel: channel)
    }

    func attach() async {
        guard case .ready(let channel) = state else { return }

        state = .attaching(channel: channel)

        let lines = await attacher.attach(name: channel, placeId: selectedId)

        state = .result(channel: channel, lines: lines)
    }
}
