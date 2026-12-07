import UIKit

/// Ends editing in whatever text field has focus, so it saves what was typed. Compose does the
/// same by clearing focus before an address is selected, added or deleted.
func resignFocus() {
    UIApplication.shared.sendAction(
        #selector(UIResponder.resignFirstResponder),
        to: nil,
        from: nil,
        for: nil
    )
}
