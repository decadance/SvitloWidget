import SvitlografUi
import Testing

@testable import Svitlograf

@MainActor
struct ShareModelTests {
    private struct FakeAttacher: ChannelAttaching {
        var lines = ["Group 2.1"]

        func attach(name: String, placeId: Int) async -> [String] {
            ["\(name)@\(placeId)"] + lines
        }
    }

    private let places = [PlaceOption(id: 1, name: "Home"), PlaceOption(id: 2, name: "Work")]

    private func model(places: [PlaceOption]? = nil, selectedId: Int = 1) -> ShareModel {
        ShareModel(places: places ?? self.places, selectedId: selectedId, attacher: FakeAttacher())
    }

    @Test func aChannelLinkIsReady() {
        let model = model()

        model.load(text: "https://t.me/svitlobot_odesa")

        #expect(model.state == .ready(channel: "svitlobot_odesa"))
    }

    @Test func aLinkInsideSharedTextIsFound() {
        let model = model()

        model.load(text: "Look at this: https://t.me/s/svitlobot_odesa/12 thanks")

        #expect(model.state == .ready(channel: "svitlobot_odesa"))
    }

    @Test func aBareNameWithAtIsAccepted() {
        let model = model()

        model.load(text: "@svitlobot_odesa")

        #expect(model.state == .ready(channel: "svitlobot_odesa"))
    }

    @Test func textWithoutALinkHasNoLink() {
        let model = model()

        model.load(text: "no channel here")

        #expect(model.state == .noLink)
    }

    @Test func thePickerIsHiddenWithOneAddress() {
        #expect(model().showsPicker)
        #expect(!model(places: [PlaceOption(id: 1, name: "Home")]).showsPicker)
    }

    @Test func attachingUsesTheSelectedAddress() async {
        let model = model(selectedId: 2)

        model.load(text: "t.me/svitlobot_odesa")
        await model.attach()

        let lines = ["svitlobot_odesa@2", "Group 2.1"]

        #expect(model.state == .result(channel: "svitlobot_odesa", lines: lines))
    }

    @Test func attachingWithoutAChannelDoesNothing() async {
        let model = model()

        model.load(text: "no channel here")
        await model.attach()

        #expect(model.state == .noLink)
    }
}
