import SwiftUI
import SvitlografUi

/// Makes the SwiftUI islands the Compose screen embeds, mapping each Kotlin spec to a dumb view.
final class NativeComponentFactory: NSObject, NativeComponents {
    func buttonRow(spec: ButtonRowSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            ButtonRowView(
                items: spec.items.enumerated().map { index, item in
                    ButtonRowItem(
                        id: index,
                        label: item.label,
                        role: IslandButtonRole(item.role),
                        symbol: item.symbol,
                        enabled: item.enabled,
                        action: item.onClick
                    )
                },
                arrangement: ButtonRowArrangement(spec.layout)
            )
        }
    }

    func toggleRow(spec: ToggleRowSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            ToggleRowView(
                title: spec.title,
                subtitle: spec.subtitle,
                isOn: spec.checked,
                onChange: { value in spec.onChange(KotlinBoolean(value: value)) }
            )
        }
    }

    func textInput(spec: TextInputSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            TextInputView(
                label: spec.config.label,
                placeholder: spec.config.placeholder,
                style: spec.config.kind === TextInputKind.link ? .link : .name,
                value: spec.value,
                identity: spec.focus.requestKey.map { String(describing: $0) } ?? "",
                focusRequested: spec.focus.requested,
                onValueChange: spec.onValueChange,
                onDone: spec.config.onDone,
                onFocusChange: { focused in
                    spec.focus.onFocusChange(KotlinBoolean(value: focused))
                },
                onFocusHandled: spec.focus.onHandled
            )
        }
    }

    func menuPicker(spec: MenuPickerSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            MenuPickerView(
                label: spec.label,
                valueText: spec.valueText,
                options: spec.options,
                selectedIndex: Int(spec.selectedIndex),
                enabled: spec.enabled,
                onSelect: { index in spec.onSelect(KotlinInt(int: Int32(index))) }
            )
        }
    }

    func segmentedPicker(spec: SegmentedPickerSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            SegmentedPickerView(
                labels: spec.labels,
                selectedIndex: Int(spec.selectedIndex),
                onSelect: { index in spec.onSelect(KotlinInt(int: Int32(index))) }
            )
        }
    }

    func placeSelector(spec: PlaceSelectorSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            PlaceSelectorView(
                labels: spec.labels,
                ids: spec.ids.map { $0.intValue },
                selectedId: Int(spec.selectedId),
                addLabel: spec.addLabel,
                onSelect: { id in spec.onSelect(KotlinInt(int: Int32(id))) },
                onAdd: spec.onAdd
            )
        }
    }

    func choiceChips(spec: ChoiceChipsSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            ChoiceChipsView(
                options: spec.options,
                selected: spec.selected,
                onSelect: spec.onSelect
            )
        }
    }

    func statusCard(state: StatusState, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: state, sizing: sizing) { state in
            StatusCard(
                model: StatusModel(state, languageTag: AppGroup.shared.languageTag),
                l10n: L10n(languageTag: AppGroup.shared.languageTag)
            )
        }
    }

    func lookPreview(spec: LookPreviewSpec, sizing: IslandSizing) -> UIViewController {
        IslandController(spec: spec, sizing: sizing) { spec in
            let languageTag = AppGroup.shared.languageTag

            return LookPreviewView(
                kind: LookKind(spec.look),
                family: LookFamily(spec.family),
                model: StatusModel(spec.state, languageTag: languageTag),
                l10n: L10n(languageTag: languageTag),
                stage: CGSize(width: spec.stageWidth, height: spec.stageHeight)
            )
        }
    }

    func update(controller: UIViewController, spec: Any) {
        (controller as? IslandUpdatable)?.apply(spec)
    }
}

private extension IslandButtonRole {
    init(_ role: SvitlografUi.ButtonRole) {
        switch role {
        case SvitlografUi.ButtonRole.filled: self = .filled
        case SvitlografUi.ButtonRole.tonal: self = .tonal
        case SvitlografUi.ButtonRole.text: self = .text
        case SvitlografUi.ButtonRole.destructive: self = .destructive
        default: self = .attention
        }
    }
}

private extension ButtonRowArrangement {
    init(_ layout: ButtonRowLayout) {
        switch layout {
        case ButtonRowLayout.flow: self = .flow
        case ButtonRowLayout.halves: self = .halves
        case ButtonRowLayout.fill: self = .fill
        default: self = .stack
        }
    }
}
