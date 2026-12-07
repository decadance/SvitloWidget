import SvitlografCore
import SwiftUI
import UIKit

/// The Share extension: a native sheet for a t.me channel link shared from Telegram or Safari.
final class ShareViewController: UIViewController {
    private let l10n = L10n(languageTag: AppGroup.shared.languageTag)
    private lazy var model = ShareModel.production(l10n: l10n)

    override func viewDidLoad() {
        super.viewDidLoad()

        embedSheet()

        let items = extensionContext?.inputItems.compactMap { $0 as? NSExtensionItem } ?? []

        Task { @MainActor in
            model.load(text: await SharedText.collect(from: items))
        }
    }

    private func embedSheet() {
        let sheet = ShareScreen(model: model, l10n: l10n, onClose: { [weak self] in self?.close() })
        let host = UIHostingController(rootView: sheet)

        addChild(host)
        host.view.frame = view.bounds
        host.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(host.view)
        host.didMove(toParent: self)
    }

    private func close() {
        extensionContext?.completeRequest(returningItems: nil)
    }
}
