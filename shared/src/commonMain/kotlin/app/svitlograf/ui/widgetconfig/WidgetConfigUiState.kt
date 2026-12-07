package app.svitlograf.ui.widgetconfig

import app.svitlograf.model.Place
import app.svitlograf.model.Power
import app.svitlograf.model.Region
import app.svitlograf.model.WidgetLook
import app.svitlograf.model.WidgetSizeClass
import app.svitlograf.ui.component.WidgetPreviewState

data class WidgetConfigItem(val place: Place, val region: Region?, val power: Power)

/** One size's row in the look picker. */
data class WidgetLookRowState(
    val size: WidgetSizeClass,
    /** The widget has this size now. */
    val current: Boolean,
    /** The look the app has chosen at this size. */
    val appLook: WidgetLook,
    /** The look index this widget picked at this size; null: the same as in the app. */
    val picked: Int?,
)

data class WidgetConfigUiState(
    val items: List<WidgetConfigItem> = emptyList(),
    /** The place this widget is bound to, if any. */
    val current: Int? = null,
    val canAdd: Boolean = true,
    /** The widget's looks can be picked: choosing an address only selects it, "Done" binds. */
    val pickLooks: Boolean = false,
    /** The id of the address the widget will show; only while [pickLooks]. */
    val selected: Int? = null,
    /** The selected address's widget, which the looks are previewed on; only while [pickLooks]. */
    val preview: WidgetPreviewState? = null,
    /** A row per size, the widget's own size first; only while [pickLooks]. */
    val rows: List<WidgetLookRowState> = emptyList(),
)

data class WidgetConfigResult(val placeId: Int, val openApp: Boolean)
