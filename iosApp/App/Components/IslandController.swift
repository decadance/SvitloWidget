import SwiftUI
import SvitlografUi

/// Lets the factory push a new spec into whichever island it made.
protocol IslandUpdatable: AnyObject {
    func apply(_ spec: Any)
}

final class IslandModel<Spec>: ObservableObject {
    @Published var spec: Spec

    init(_ spec: Spec) {
        self.spec = spec
    }
}

/// Observes the island's model, so a new spec redraws the content.
struct IslandHost<Spec, Content: View>: View {
    @ObservedObject var model: IslandModel<Spec>
    let report: (Double) -> Void
    let content: (Spec) -> Content

    var body: some View {
        IslandRoot(report: report) { content(model.spec) }
    }
}

/// A transparent hosting controller for one native island over the Compose canvas.
final class IslandController<Spec, Content: View>: UIHostingController<IslandHost<Spec, Content>>,
    IslandUpdatable {
    private let model: IslandModel<Spec>

    init(spec: Spec, sizing: IslandSizing, content: @escaping (Spec) -> Content) {
        let model = IslandModel(spec)

        self.model = model
        super.init(
            rootView: IslandHost(
                model: model,
                report: { height in sizing.report(height: height) },
                content: content
            )
        )

        view.backgroundColor = .clear
        safeAreaRegions = []
    }

    @available(*, unavailable)
    required dynamic init?(coder aDecoder: NSCoder) {
        nil
    }

    func apply(_ spec: Any) {
        guard let typed = spec as? Spec else { return }

        model.spec = typed
    }
}
