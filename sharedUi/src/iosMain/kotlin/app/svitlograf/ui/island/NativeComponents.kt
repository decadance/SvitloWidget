package app.svitlograf.ui.island

import androidx.compose.runtime.staticCompositionLocalOf
import app.svitlograf.ui.status.StatusState
import platform.UIKit.UIViewController

/** Makes the native SwiftUI views the iOS actuals embed; the app passes its Swift factory. */
interface NativeComponents {
    fun buttonRow(spec: ButtonRowSpec, sizing: IslandSizing): UIViewController

    fun toggleRow(spec: ToggleRowSpec, sizing: IslandSizing): UIViewController

    fun textInput(spec: TextInputSpec, sizing: IslandSizing): UIViewController

    fun menuPicker(spec: MenuPickerSpec, sizing: IslandSizing): UIViewController

    fun segmentedPicker(spec: SegmentedPickerSpec, sizing: IslandSizing): UIViewController

    fun placeSelector(spec: PlaceSelectorSpec, sizing: IslandSizing): UIViewController

    fun choiceChips(spec: ChoiceChipsSpec, sizing: IslandSizing): UIViewController

    fun statusCard(state: StatusState, sizing: IslandSizing): UIViewController

    fun lookPreview(spec: LookPreviewSpec, sizing: IslandSizing): UIViewController

    /**
     * Hands [spec] (one of the *Spec classes, or a StatusState) to a view this factory made; a
     * [LookPreviewSpec] goes to a look preview.
     */
    fun update(controller: UIViewController, spec: Any)
}

val LocalNativeComponents = staticCompositionLocalOf<NativeComponents> {
    error("MainViewController provides the native components")
}
