package app.svitlograf.apple

import app.svitlograf.model.WidgetLook

/** The widget looks of the iOS families, for the widget's Edit menu and its views. */
object AppleLooks {
    /** The looks [family] offers, in picker order. */
    fun looks(family: AppleWidgetFamily): List<WidgetLook> = family.sizeClass.looks

    /**
     * The look a widget of [family] shows: its [own] choice when [family] offers it, else the
     * app's.
     */
    fun resolve(family: AppleWidgetFamily, own: WidgetLook?): WidgetLook =
        AppGroup.prefs.widgets
            .looks()
            .override(family.sizeClass, own)
            .look(family.sizeClass)
}
