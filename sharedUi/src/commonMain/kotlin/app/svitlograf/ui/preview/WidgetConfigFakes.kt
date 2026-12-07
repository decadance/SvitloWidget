package app.svitlograf.ui.preview

import app.svitlograf.model.Power
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.widgetconfig.WidgetConfigItem
import app.svitlograf.ui.widgetconfig.WidgetConfigUiState
import app.svitlograf.ui.widgetconfig.WidgetLookRowState

/** The widget place picker's preview state: three addresses, the widget bound to the first. */
object WidgetConfigFakes {
    /** The widget on the home address, which the looks are previewed on. */
    val preview = MainScreenFakes.singlePlace.widget

    /** [preview] at the smallest size. */
    val smallPreview = preview.sized(WidgetSizeClass.S11)

    /** A 2×2 widget with its own look picked, and a 4×3+ one that follows the app. */
    val currentRow = WidgetLookRowState(
        size = WidgetSizeClass.S22,
        current = true,
        appLook = WidgetSizeClass.S22.looks[WidgetSizeClass.S22.defaultIndex],
        picked = 2,
    )
    val appLookRow = WidgetLookRowState(
        size = WidgetSizeClass.S43,
        current = false,
        appLook = WidgetSizeClass.S43.looks[WidgetSizeClass.S43.defaultIndex],
        picked = null,
    )

    /** A row per size, the 2×2 widget's own first. */
    val rows = listOf(currentRow) + WidgetSizeClass.entries
        .filter { it != currentRow.size }
        .map { size ->
            WidgetLookRowState(
                size = size,
                current = false,
                appLook = size.looks[size.defaultIndex],
                picked = null,
            )
        }

    val bound = WidgetConfigUiState(
        items = listOf(
            WidgetConfigItem(PreviewFakes.homePlace, PreviewFakes.region, Power.ON),
            WidgetConfigItem(PreviewFakes.workPlace, PreviewFakes.region, Power.OFF),
            WidgetConfigItem(PreviewFakes.momPlace, region = null, power = Power.UNKNOWN),
        ),
        current = PreviewFakes.homePlace.id,
    )

    /** [bound] where the looks can be picked, the home address selected. */
    val pickingLooks = bound.copy(
        pickLooks = true,
        selected = PreviewFakes.homePlace.id,
        preview = preview,
        rows = rows,
    )
}
