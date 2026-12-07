import SvitlografUi
import SwiftUI

/// The shared Compose settings screen.
struct ComposeScreen: UIViewControllerRepresentable {
    let model: AppModel

    func makeUIViewController(context: Context) -> UIViewController {
        let controller = MainViewControllerKt.mainViewController(
            components: model.components,
            shell: model.shell,
            inbox: model.inbox
        )

        // Islands sit above the Compose canvas; this keeps them from drawing under the nav bar.
        controller.view.clipsToBounds = true

        return controller
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
