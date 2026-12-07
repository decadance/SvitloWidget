import Testing

@testable import Svitlograf

struct EditedTextTests {
    @Test func followsTheOutsideValueWhileNotEdited() {
        var edited = EditedText(text: "Home", identity: "1")

        edited.receive(outside: "Work", identity: "1", focused: false)

        #expect(edited.text == "Work")
    }

    @Test func keepsWhatIsTypedWhileFocused() {
        var edited = EditedText(text: "Hom", identity: "1")

        edited.edit("Home")
        edited.receive(outside: "Hom", identity: "1", focused: true)

        #expect(edited.text == "Home")
    }

    @Test func aFocusedFieldShowsTheNewAddressAfterAPlaceChange() {
        var edited = EditedText(text: "", identity: "2")

        edited.receive(outside: "Home", identity: "1", focused: true)

        #expect(edited.text == "Home")
    }

    @Test func theSameIdentityDoesNotResetAFocusedField() {
        var edited = EditedText(text: "Home", identity: "1")

        edited.edit("Homes")
        edited.receive(outside: "Home", identity: "1", focused: true)
        edited.receive(outside: "Home", identity: "1", focused: true)

        #expect(edited.text == "Homes")
    }
}
