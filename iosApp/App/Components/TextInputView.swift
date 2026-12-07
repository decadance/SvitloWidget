import SwiftUI

enum TextInputStyle {
    case name, link
}

/// The text a field shows. It follows the outside value, except while being edited, and always
/// when the field starts to stand for another thing (another address): a focused field must not
/// keep the old address's name.
struct EditedText: Equatable {
    private(set) var text: String
    private var identity: String

    init(text: String, identity: String) {
        self.text = text
        self.identity = identity
    }

    mutating func receive(outside: String, identity: String, focused: Bool) {
        if identity != self.identity {
            self.identity = identity
            text = outside
        } else if !focused {
            text = outside
        }
    }

    mutating func edit(_ newText: String) {
        text = newText
    }
}

/// A single-line text field with its label above. The text is local state, taken from the
/// outside only while the field is not being edited. The field is a system control, so it adopts
/// the iOS 26 look by itself.
struct TextInputView: View {
    let label: String
    let placeholder: String
    let style: TextInputStyle
    let value: String
    let identity: String
    let onValueChange: (String) -> Void
    let onDone: () -> Void
    let onFocusChange: (Bool) -> Void
    let focusRequested: Bool
    let onFocusHandled: () -> Void

    @State private var edited: EditedText
    @State private var wantsFocus: Bool
    @FocusState private var focused: Bool

    init(
        label: String,
        placeholder: String,
        style: TextInputStyle,
        value: String,
        identity: String,
        focusRequested: Bool,
        onValueChange: @escaping (String) -> Void,
        onDone: @escaping () -> Void,
        onFocusChange: @escaping (Bool) -> Void,
        onFocusHandled: @escaping () -> Void
    ) {
        self.label = label
        self.placeholder = placeholder
        self.style = style
        self.value = value
        self.identity = identity
        self.focusRequested = focusRequested
        self.onValueChange = onValueChange
        self.onDone = onDone
        self.onFocusChange = onFocusChange
        self.onFocusHandled = onFocusHandled
        _edited = State(initialValue: EditedText(text: value, identity: identity))
        _wantsFocus = State(initialValue: focusRequested)
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(label).font(.caption).foregroundStyle(.secondary)

            field
                .textFieldStyle(.roundedBorder)
                .submitLabel(.done)
                .focused($focused)
                .onSubmit {
                    onDone()
                    focused = false
                }
        }
        .onAppear(perform: takeRequestedFocus)
        .onChange(of: focusRequested) { _, requested in
            if requested {
                wantsFocus = true
                takeRequestedFocus()
            }
        }
        .onChange(of: focused) { _, isFocused in onFocusChange(isFocused) }
        .onChange(of: value) { _, outside in
            edited.receive(outside: outside, identity: identity, focused: focused)
        }
        .onChange(of: identity) { _, _ in
            edited.receive(outside: value, identity: identity, focused: focused)
        }
    }

    @ViewBuilder private var field: some View {
        let field = TextField(placeholder, text: textBinding)

        switch style {
        case .name:
            field.textInputAutocapitalization(.sentences)
        case .link:
            field
                .keyboardType(.URL)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
        }
    }

    private var textBinding: Binding<String> {
        Binding(
            get: { edited.text },
            set: { newText in
                edited.edit(newText)
                onValueChange(newText)
            }
        )
    }

    private func takeRequestedFocus() {
        guard wantsFocus else { return }

        wantsFocus = false
        focused = true
        onFocusHandled()
    }
}

#Preview("Name light") {
    TextInputView(
        label: "Address name",
        placeholder: "For example, Home",
        style: .name,
        value: "Дім",
        identity: "1",
        focusRequested: false,
        onValueChange: { _ in },
        onDone: {},
        onFocusChange: { _ in },
        onFocusHandled: {}
    )
    .padding()
}

#Preview("Link dark") {
    TextInputView(
        label: "Channel link",
        placeholder: "t.me/svitlobot_…",
        style: .link,
        value: "",
        identity: "",
        focusRequested: false,
        onValueChange: { _ in },
        onDone: {},
        onFocusChange: { _ in },
        onFocusHandled: {}
    )
    .padding()
    .preferredColorScheme(.dark)
}
