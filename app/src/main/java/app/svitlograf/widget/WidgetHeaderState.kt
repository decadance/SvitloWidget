package app.svitlograf.widget

/** The widget's header: status badge, status, the line under it and the refresh button. */
class WidgetHeaderState(
    /** The status badge; null on narrow widgets, which have no room for it. */
    val badge: BadgeState?,
    /** "Power on", "Power off", a setup prompt or "unknown". */
    val status: String,
    /** The status's text size, sp: bigger on tall widgets. */
    val statusSizeSp: Float,
    /** The actual state next to the status; null: no channel. */
    val fact: FactState?,
    /**
     * The line under the status: the address and fetch time, the next switch or an idle text when
     * there is no pill, or the emergency note when there is no room for the banner.
     */
    val subtitle: String,
    /** The refresh button's content description; null hides the button. */
    val refreshDescription: String?,
)
